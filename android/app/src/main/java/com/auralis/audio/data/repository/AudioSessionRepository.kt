package com.auralis.audio.data.repository

import android.opengl.GLSurfaceView
import android.util.Log
import com.auralis.audio.data.local.preferences.PersistedPlaybackSession
import com.auralis.audio.data.local.preferences.PersistedVisualizerSettings
import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.AudioPreset
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.EffectPreset
import com.auralis.audio.domain.model.EqChannelAssignment
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.LaserShowBeamStyle
import com.auralis.audio.domain.model.LaserShowOperatingMode
import com.auralis.audio.domain.model.LaserShowPreset
import com.auralis.audio.domain.model.LaserShowSceneType
import com.auralis.audio.domain.model.LaserShowSettings
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.ParametricEqBand
import com.auralis.audio.domain.model.ParametricFilterType
import com.auralis.audio.domain.model.PlaybackState
import com.auralis.audio.domain.model.RepeatMode
import com.auralis.audio.domain.model.ReverbPreset
import com.auralis.audio.domain.model.VisualPreset
import com.auralis.audio.domain.model.VisualizationAutoSwitchConfig
import com.auralis.audio.domain.model.VisualizationCategory
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizationPerformanceMode
import com.auralis.audio.domain.model.VisualizationPlaylist
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.domain.model.VisualizerState
import com.auralis.audio.dsp.AuralisEffectsAudioProcessor
import com.auralis.audio.dsp.AuralisEqAudioProcessor
import com.auralis.audio.dsp.DspEngine
import com.auralis.audio.playback.PlaybackController
import com.auralis.audio.visualization.AuralisVisualizerEngine
import com.auralis.audio.visualization.VisualizerEngine
import com.auralis.audio.visualization.engine.VisualizationRegistry
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Coordinates the decoupled playback, DSP, visualization, and preset layers.
 * Control mode or EQ topology switches never reset any state held in [DspEngine] or repositories.
 */
class AudioSessionRepository(
    private val playbackController: PlaybackController,
    private val dspEngine: DspEngine,
    private val visualizerEngine: VisualizerEngine,
    private val presetRepository: PresetRepository,
    private val settingsRepository: SettingsRepository,
    private val visualPresetRepository: VisualPresetRepository = VisualPresetRepository()
) {
    companion object {
        private const val TAG = "AudioSessionRepository"
        private const val PERSIST_DEBOUNCE_MS = 250L
        private const val POSITION_SAVE_INTERVAL_MS = 5_000L

        private fun safeLogW(msg: String, tr: Throwable? = null) {
            runCatching { Log.w(TAG, msg, tr) }
        }
    }

    private val repoExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        safeLogW("Unhandled coroutine exception in AudioSessionRepository", throwable)
    }
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + repoExceptionHandler)
    private var eqPersistJob: Job? = null
    private var effectsPersistJob: Job? = null
    private var visualizerPersistJob: Job? = null
    private var laserShowPersistJob: Job? = null
    private var volumePersistJob: Job? = null
    private var autoSwitchJob: Job? = null

    private val surfaceLock = Any()
    private val activeVisualizerSurfaces = mutableSetOf<String>()
    private val activeSpectrumConsumers = mutableSetOf<String>()
    private val isVisualizerSurfaceActive: Boolean
        get() = synchronized(surfaceLock) { activeVisualizerSurfaces.isNotEmpty() }
    val hasActiveSpectrumConsumer: Boolean
        get() = synchronized(surfaceLock) { activeSpectrumConsumers.isNotEmpty() }

    @Volatile
    private var uiForegroundActive: Boolean = true

    val isUiForegroundActive: Boolean
        get() = uiForegroundActive

    @Volatile
    private var sessionPersistenceArmed: Boolean = false

    val playbackState: StateFlow<PlaybackState> = playbackController.playbackState
    val equalizerState: StateFlow<EqualizerState> = dspEngine.equalizerState
    val effectsState: StateFlow<AudioEffectsState> = dspEngine.effectsState
    val visualizerState: StateFlow<VisualizerState> = visualizerEngine.visualizerState
    val visualPresets: Flow<List<VisualPreset>> = visualPresetRepository.presets

    val compositeVisualizerRenderer: GLSurfaceView.Renderer?
        get() = (visualizerEngine as? AuralisVisualizerEngine)?.compositeRenderer

    val isPlaybackEngineConnected: Boolean get() = playbackController.isEngineConnected
    val isNativeDspAttached: Boolean get() = dspEngine.isNativeDspAttached
    val eqDiagnostics: AuralisEqAudioProcessor.EqDiagnostics
        get() = dspEngine.eqAudioProcessor.getDiagnostics()
    val effectsDiagnostics: AuralisEffectsAudioProcessor.EffectsDiagnostics
        get() = dspEngine.effectsAudioProcessor.getDiagnostics()

    private data class PlaybackSessionStructure(
        val queueIds: List<String>,
        val currentTrackId: String?,
        val repeatMode: RepeatMode,
        val shuffleEnabled: Boolean,
        val isPlaying: Boolean
    )

    init {
        syncVisualizerTapState()
        repoScope.launch {
            var lastSavedStructure: PlaybackSessionStructure? = null
            var lastSeenQueueRef: List<AudioTrack>? = null
            var cachedQueueIds: List<String> = emptyList()
            var lastPositionSavedAtMs = 0L
            playbackController.playbackState
                .catch { err -> safeLogW("Failed observing playback session for persistence", err) }
                .collect { state ->
                    if (!sessionPersistenceArmed) {
                        if (state.queue.isEmpty()) return@collect
                        sessionPersistenceArmed = true
                    }
                    val queueChanged = state.queue !== lastSeenQueueRef
                    val currentTrackId = state.currentTrack?.id
                    val now = System.currentTimeMillis()
                    val savedStructure = lastSavedStructure
                    val structureChanged = if (savedStructure != null) {
                        queueChanged ||
                            currentTrackId != savedStructure.currentTrackId ||
                            state.repeatMode != savedStructure.repeatMode ||
                            state.shuffleEnabled != savedStructure.shuffleEnabled ||
                            state.isPlaying != savedStructure.isPlaying
                    } else {
                        true
                    }
                    val periodicPositionDue = state.isPlaying &&
                        state.queue.isNotEmpty() &&
                        (now - lastPositionSavedAtMs) >= POSITION_SAVE_INTERVAL_MS

                    if (structureChanged || periodicPositionDue) {
                        if (queueChanged) {
                            lastSeenQueueRef = state.queue
                            cachedQueueIds = state.queue.map { it.id }
                        }
                        val structure = PlaybackSessionStructure(
                            queueIds = cachedQueueIds,
                            currentTrackId = currentTrackId,
                            repeatMode = state.repeatMode,
                            shuffleEnabled = state.shuffleEnabled,
                            isPlaying = state.isPlaying
                        )
                        if (structure != lastSavedStructure || periodicPositionDue) {
                            lastSavedStructure = structure
                            lastPositionSavedAtMs = now
                            runCatching {
                                settingsRepository.savePlaybackSession(
                                    PersistedPlaybackSession(
                                        queueTrackIds = structure.queueIds,
                                        currentTrackId = structure.currentTrackId,
                                        positionMs = state.positionMs,
                                        repeatMode = structure.repeatMode,
                                        shuffleEnabled = structure.shuffleEnabled
                                    )
                                )
                            }.onFailure { safeLogW("Failed persisting playback session", it) }
                        }
                    }
                }
        }
    }

    suspend fun restorePersistedEqualizer() {
        val snapshot = settingsRepository.loadEqualizerSnapshot()
        if (snapshot != null) {
            dspEngine.restoreEqualizerState(snapshot)
        }
    }

    suspend fun restorePersistedEffects() {
        val snapshot = settingsRepository.loadEffectsSnapshot()
        if (snapshot != null) {
            dspEngine.restoreEffectsState(snapshot)
        }
    }

    suspend fun restorePersistedVisualizer() {
        val persisted = settingsRepository.loadVisualizerSettings()
        if (persisted != null) {
            visualizerEngine.restoreVisualizerSettings(
                enabled = persisted.enabled,
                targetFps = persisted.targetFps,
                quality = persisted.quality,
                brightness = persisted.brightness,
                audioSensitivity = persisted.audioSensitivity,
                beatSensitivity = persisted.beatSensitivity,
                delayMs = persisted.visualizationDelayMs
            )
            visualizerEngine.restoreVisualConfigs(
                configs = persisted.perVisualizationConfigs,
                activeId = persisted.activeVisualizationId,
                favoriteIds = persisted.favoriteVisualizationIds
            )
            visualizerEngine.restoreRecentVisualizations(persisted.recentVisualizationIds)
            visualizerEngine.setVisualizationQueue(persisted.visualizationQueue)
            val mergedPlaylists = VisualizationRegistry.builtInPlaylists + persisted.customPlaylists
            visualizerEngine.setVisualizationPlaylists(mergedPlaylists, persisted.activePlaylistId)
            visualizerEngine.updatePerformanceMode(persisted.performanceMode)
            visualizerEngine.updateAutoSwitchConfig(persisted.autoSwitchConfig)

            val laserSettings = settingsRepository.loadLaserShowSettings()
            val laserCustomPresets = settingsRepository.loadLaserShowCustomPresets()
            val laserActivePresetId = settingsRepository.loadLaserShowActivePresetId()
            visualizerEngine.restoreLaserShowState(
                settings = laserSettings,
                customPresets = laserCustomPresets,
                activePresetId = laserActivePresetId
            )

            when (persisted.visualizationMode) {
                VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
                VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> {
                    visualizerEngine.restoreOscilloscopeState(
                        mode = persisted.visualizationMode,
                        settings = persisted.oscilloscopeSettings
                    )
                }
                VisualizationEngineMode.LASER_SHOW -> {
                    visualizerEngine.updateOscilloscopeSettings(persisted.oscilloscopeSettings)
                    visualizerEngine.setVisualizationMode(VisualizationEngineMode.LASER_SHOW)
                }
                VisualizationEngineMode.AURALIS_VISUAL_ENGINE -> {
                    visualizerEngine.updateOscilloscopeSettings(persisted.oscilloscopeSettings)
                }
            }
            restartAutoSwitchLoop()
        } else {
            val laserSettings = settingsRepository.loadLaserShowSettings()
            val laserCustomPresets = settingsRepository.loadLaserShowCustomPresets()
            val laserActivePresetId = settingsRepository.loadLaserShowActivePresetId()
            visualizerEngine.restoreLaserShowState(
                settings = laserSettings,
                customPresets = laserCustomPresets,
                activePresetId = laserActivePresetId
            )
        }
        syncVisualizerTapState()
    }

    suspend fun restorePersistedPlaybackParameters() {
        val (speed, pitch) = settingsRepository.loadPlaybackParameters()
        playbackController.setPlaybackParameters(speed, pitch)
        val (volume, isMuted) = settingsRepository.loadPlayerVolume()
        playbackController.setVolume(volume)
        playbackController.setMuted(isMuted)
    }

    suspend fun restorePersistedQueue(availableTracks: List<AudioTrack>) {
        try {
            if (playbackController.playbackState.value.queue.isNotEmpty()) return
            val session = settingsRepository.loadPlaybackSession()
            if (session.queueTrackIds.isEmpty()) {
                if (session.repeatMode != RepeatMode.OFF || session.shuffleEnabled) {
                    playbackController.restoreQueueState(
                        tracks = emptyList(),
                        startIndex = 0,
                        positionMs = 0L,
                        repeatMode = session.repeatMode,
                        shuffleEnabled = session.shuffleEnabled
                    )
                }
                return
            }
            val byId = availableTracks.associateBy { it.id }
            val resolvedTracks = session.queueTrackIds.mapNotNull { byId[it] }
            if (resolvedTracks.isEmpty()) return
            val targetIdx = session.currentTrackId
                ?.let { targetId -> resolvedTracks.indexOfFirst { it.id == targetId } }
                ?.takeIf { it >= 0 }
                ?: 0
            playbackController.restoreQueueState(
                tracks = resolvedTracks,
                startIndex = targetIdx,
                positionMs = session.positionMs,
                repeatMode = session.repeatMode,
                shuffleEnabled = session.shuffleEnabled
            )
        } finally {
            sessionPersistenceArmed = true
        }
    }

    suspend fun loadTrack(track: AudioTrack) {
        sessionPersistenceArmed = true
        playbackController.loadTrack(track)
    }

    suspend fun loadQueue(tracks: List<AudioTrack>, startIndex: Int = 0, autoPlay: Boolean = true) {
        sessionPersistenceArmed = true
        playbackController.loadQueue(tracks, startIndex, autoPlay)
    }

    suspend fun addToQueue(track: AudioTrack) {
        sessionPersistenceArmed = true
        playbackController.addToQueue(track)
    }

    suspend fun removeFromQueue(index: Int) = playbackController.removeFromQueue(index)
    suspend fun moveQueueItem(fromIndex: Int, toIndex: Int) = playbackController.moveQueueItem(fromIndex, toIndex)
    suspend fun clearQueue() {
        sessionPersistenceArmed = true
        playbackController.clearQueue()
    }

    suspend fun playTrackAt(index: Int) = playbackController.playTrackAt(index)
    suspend fun play() = playbackController.play()
    suspend fun pause() = playbackController.pause()
    suspend fun stop() = playbackController.stop()
    suspend fun seekTo(positionMs: Long) = playbackController.seekTo(positionMs)
    suspend fun skipToNext() = playbackController.skipToNext()
    suspend fun skipToPrevious() = playbackController.skipToPrevious()
    suspend fun setRepeatMode(mode: RepeatMode) = playbackController.setRepeatMode(mode)
    suspend fun setShuffleEnabled(enabled: Boolean) = playbackController.setShuffleEnabled(enabled)

    suspend fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        val pitch = playbackState.value.playbackPitch
        playbackController.setPlaybackParameters(clamped, pitch)
        settingsRepository.savePlaybackParameters(clamped, pitch)
    }

    suspend fun setPlaybackPitch(pitch: Float) {
        val speed = playbackState.value.playbackSpeed
        val clamped = pitch.coerceIn(0.5f, 2.0f)
        playbackController.setPlaybackParameters(speed, clamped)
        settingsRepository.savePlaybackParameters(speed, clamped)
    }

    suspend fun resetPlaybackParameters() {
        playbackController.setPlaybackParameters(1.0f, 1.0f)
        settingsRepository.savePlaybackParameters(1.0f, 1.0f)
    }

    suspend fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        playbackController.setVolume(clamped)
        volumePersistJob?.cancel()
        volumePersistJob = repoScope.launch {
            delay(PERSIST_DEBOUNCE_MS)
            val state = playbackController.playbackState.value
            settingsRepository.savePlayerVolume(state.volume, state.isMuted)
        }
    }

    suspend fun setMuted(muted: Boolean) {
        playbackController.setMuted(muted)
        volumePersistJob?.cancel()
        val state = playbackController.playbackState.value
        settingsRepository.savePlayerVolume(state.volume, state.isMuted)
    }

    suspend fun toggleMute() {
        setMuted(!playbackController.playbackState.value.isMuted)
    }

    private fun scheduleEqPersist(immediate: Boolean = false) {
        eqPersistJob?.cancel()
        if (immediate) {
            eqPersistJob = repoScope.launch {
                settingsRepository.saveEqualizerSnapshot(dspEngine.equalizerState.value)
            }
        } else {
            eqPersistJob = repoScope.launch {
                delay(PERSIST_DEBOUNCE_MS)
                settingsRepository.saveEqualizerSnapshot(dspEngine.equalizerState.value)
            }
        }
    }

    private fun scheduleEffectsPersist(immediate: Boolean = false) {
        effectsPersistJob?.cancel()
        if (immediate) {
            effectsPersistJob = repoScope.launch {
                settingsRepository.saveEffectsSnapshot(dspEngine.effectsState.value)
            }
        } else {
            effectsPersistJob = repoScope.launch {
                delay(PERSIST_DEBOUNCE_MS)
                settingsRepository.saveEffectsSnapshot(dspEngine.effectsState.value)
            }
        }
    }

    private suspend fun updateAndPersistEq(
        immediate: Boolean = false,
        transform: (EqualizerState) -> EqualizerState
    ) {
        dspEngine.updateEqualizer(transform)
        scheduleEqPersist(immediate)
    }

    private suspend fun updateAndPersistEffects(
        immediate: Boolean = false,
        transform: (AudioEffectsState) -> AudioEffectsState
    ) {
        dspEngine.updateEffects(transform)
        scheduleEffectsPersist(immediate)
    }

    suspend fun setEqualizerEnabled(enabled: Boolean) {
        updateAndPersistEq(immediate = true) { it.copy(enabled = enabled) }
    }

    suspend fun setEqualizerTopology(topology: EqualizerTopology) {
        updateAndPersistEq(immediate = true) { it.copy(topology = topology) }
    }

    suspend fun setPreampDb(preampDb: Float) {
        updateAndPersistEq { it.copy(preampDb = preampDb.coerceIn(-12f, 12f), activePresetId = null) }
    }

    suspend fun setBassDb(bassDb: Float) {
        updateAndPersistEq { it.copy(bassDb = bassDb.coerceIn(-12f, 12f), activePresetId = null) }
    }

    suspend fun setTrebleDb(trebleDb: Float) {
        updateAndPersistEq { it.copy(trebleDb = trebleDb.coerceIn(-12f, 12f), activePresetId = null) }
    }

    suspend fun setGainRangeDb(rangeDb: Float) {
        val clampedRange = rangeDb.coerceIn(6f, 24f)
        updateAndPersistEq { current ->
            current.copy(
                gainRangeDb = clampedRange,
                graphicBands = current.graphicBands.map {
                    it.copy(gainDb = it.gainDb.coerceIn(-clampedRange, clampedRange))
                },
                parametricBands = current.parametricBands.map {
                    it.copy(gainDb = it.gainDb.coerceIn(-clampedRange, clampedRange))
                }
            )
        }
    }

    suspend fun setStereoLinkEnabled(linked: Boolean) {
        updateAndPersistEq { it.copy(stereoLinkEnabled = linked) }
    }

    suspend fun selectParametricBand(bandId: String) {
        updateAndPersistEq { it.copy(selectedParametricBandId = bandId) }
    }

    suspend fun setGraphicBandGain(bandIndex: Int, gainDb: Float) {
        updateAndPersistEq { current ->
            val range = current.gainRangeDb
            val clamped = gainDb.coerceIn(-range, range)
            current.copy(
                activePresetId = null,
                graphicBands = current.graphicBands.map { band ->
                    if (band.index == bandIndex) band.copy(gainDb = clamped) else band
                }
            )
        }
    }

    suspend fun setGraphicBandEnabled(bandIndex: Int, enabled: Boolean) {
        updateAndPersistEq { current ->
            current.copy(
                activePresetId = null,
                graphicBands = current.graphicBands.map { band ->
                    if (band.index == bandIndex) band.copy(enabled = enabled) else band
                }
            )
        }
    }

    suspend fun addParametricBand() {
        updateAndPersistEq { current ->
            if (current.parametricBands.size >= EqualizerState.MAX_PARAMETRIC_BANDS) {
                return@updateAndPersistEq current
            }
            val newId = "peq_${UUID.randomUUID().toString().take(8)}"
            val newBand = ParametricEqBand(
                id = newId,
                enabled = true,
                frequencyHz = 1000f,
                gainDb = 0f,
                qFactor = 1.0f,
                filterType = ParametricFilterType.PEAKING,
                channel = EqChannelAssignment.STEREO_LINKED
            )
            current.copy(
                activePresetId = null,
                parametricBands = current.parametricBands + newBand,
                selectedParametricBandId = newId
            )
        }
    }

    suspend fun removeParametricBand(bandId: String) {
        updateAndPersistEq { current ->
            if (current.parametricBands.size <= 1) return@updateAndPersistEq current
            val remaining = current.parametricBands.filterNot { it.id == bandId }
            val nextSelected = if (current.selectedParametricBandId == bandId) {
                remaining.firstOrNull()?.id ?: ""
            } else {
                current.selectedParametricBandId
            }
            current.copy(
                activePresetId = null,
                parametricBands = remaining,
                selectedParametricBandId = nextSelected
            )
        }
    }

    suspend fun updateParametricBand(
        bandId: String,
        enabled: Boolean? = null,
        frequencyHz: Float? = null,
        gainDb: Float? = null,
        qFactor: Float? = null,
        filterType: ParametricFilterType? = null,
        channel: EqChannelAssignment? = null
    ) {
        updateAndPersistEq { current ->
            val range = current.gainRangeDb
            current.copy(
                activePresetId = null,
                parametricBands = current.parametricBands.map { band ->
                    if (band.id == bandId) {
                        band.copy(
                            enabled = enabled ?: band.enabled,
                            frequencyHz = (frequencyHz ?: band.frequencyHz).coerceIn(20f, 20000f),
                            gainDb = (gainDb ?: band.gainDb).coerceIn(-range, range),
                            qFactor = (qFactor ?: band.qFactor).coerceIn(0.2f, 12f),
                            filterType = filterType ?: band.filterType,
                            channel = channel ?: band.channel
                        )
                    } else {
                        band
                    }
                }
            )
        }
    }

    suspend fun resetEqualizer() {
        eqPersistJob?.cancel()
        dspEngine.resetEqualizer()
        settingsRepository.setActivePresetId(null)
        settingsRepository.saveEqualizerSnapshot(dspEngine.equalizerState.value)
    }

    suspend fun updateEffects(transform: (AudioEffectsState) -> AudioEffectsState) {
        updateAndPersistEffects { current ->
            transform(current).copy(activeEffectPresetId = null)
        }
    }

    suspend fun setReverbPreset(preset: ReverbPreset) {
        updateAndPersistEffects(immediate = true) { current ->
            when (preset) {
                ReverbPreset.NONE -> current.copy(
                    reverbPreset = ReverbPreset.NONE,
                    reverbEnabled = false,
                    activeEffectPresetId = null
                )
                ReverbPreset.SMALL_ROOM -> current.copy(
                    reverbPreset = preset,
                    reverbEnabled = true,
                    reverbRoomSize = 0.28f,
                    reverbDecaySeconds = 0.8f,
                    reverbDamping = 0.55f,
                    reverbWetMix = 0.18f,
                    reverbDryLevel = 0.92f,
                    reverbPreDelayMs = 8f,
                    activeEffectPresetId = null
                )
                ReverbPreset.STUDIO -> current.copy(
                    reverbPreset = preset,
                    reverbEnabled = true,
                    reverbRoomSize = 0.48f,
                    reverbDecaySeconds = 1.4f,
                    reverbDamping = 0.42f,
                    reverbWetMix = 0.24f,
                    reverbDryLevel = 0.9f,
                    reverbPreDelayMs = 14f,
                    activeEffectPresetId = null
                )
                ReverbPreset.CONCERT_HALL -> current.copy(
                    reverbPreset = preset,
                    reverbEnabled = true,
                    reverbRoomSize = 0.85f,
                    reverbDecaySeconds = 3.1f,
                    reverbDamping = 0.30f,
                    reverbWetMix = 0.34f,
                    reverbDryLevel = 0.85f,
                    reverbPreDelayMs = 28f,
                    activeEffectPresetId = null
                )
                ReverbPreset.PLATE -> current.copy(
                    reverbPreset = preset,
                    reverbEnabled = true,
                    reverbRoomSize = 0.62f,
                    reverbDecaySeconds = 2.0f,
                    reverbDamping = 0.22f,
                    reverbWetMix = 0.28f,
                    reverbDryLevel = 0.88f,
                    reverbPreDelayMs = 4f,
                    activeEffectPresetId = null
                )
                ReverbPreset.CUSTOM -> current.copy(
                    reverbPreset = ReverbPreset.CUSTOM,
                    reverbEnabled = true,
                    activeEffectPresetId = null
                )
            }
        }
    }

    suspend fun resetEffects() {
        effectsPersistJob?.cancel()
        dspEngine.resetEffects()
        settingsRepository.saveEffectsSnapshot(dspEngine.effectsState.value)
    }

    // Combined EQ Presets
    suspend fun applyPreset(preset: AudioPreset) {
        eqPersistJob?.cancel()
        effectsPersistJob?.cancel()
        dspEngine.updateEqualizer { preset.equalizerState.copy(activePresetId = preset.id) }
        dspEngine.updateEffects { preset.effectsState }
        settingsRepository.setActivePresetId(preset.id)
        settingsRepository.saveEqualizerSnapshot(dspEngine.equalizerState.value)
        settingsRepository.saveEffectsSnapshot(dspEngine.effectsState.value)
    }

    suspend fun saveCurrentAsPreset(name: String): AudioPreset {
        val eq = equalizerState.value
        val fx = effectsState.value
        val saved = presetRepository.saveCustomPreset(name, eq, fx)
        dspEngine.updateEqualizer { it.copy(activePresetId = saved.id) }
        settingsRepository.setActivePresetId(saved.id)
        settingsRepository.saveEqualizerSnapshot(dspEngine.equalizerState.value)
        return saved
    }

    suspend fun updateExistingPreset(presetId: String): AudioPreset? {
        val updated = presetRepository.updateCustomPreset(
            existingId = presetId,
            equalizerState = equalizerState.value,
            effectsState = effectsState.value
        ) ?: return null
        dspEngine.updateEqualizer { it.copy(activePresetId = updated.id) }
        settingsRepository.saveEqualizerSnapshot(dspEngine.equalizerState.value)
        return updated
    }

    suspend fun renameCustomPreset(presetId: String, newName: String) {
        presetRepository.renameCustomPreset(presetId, newName)
    }

    suspend fun duplicatePreset(sourceId: String): AudioPreset? {
        val copy = presetRepository.duplicatePreset(sourceId) ?: return null
        applyPreset(copy)
        return copy
    }

    suspend fun exportAudioPresetJson(presetId: String): String? =
        presetRepository.exportAudioPresetJson(presetId)

    suspend fun importAudioPresetJson(rawJson: String): Result<AudioPreset> {
        val res = presetRepository.importAudioPresetJson(rawJson)
        res.onSuccess { applyPreset(it) }
        return res
    }

    suspend fun deleteCustomPreset(presetId: String) {
        presetRepository.deleteCustomPreset(presetId)
        if (equalizerState.value.activePresetId == presetId) {
            updateAndPersistEq { it.copy(activePresetId = null) }
            settingsRepository.setActivePresetId(null)
        }
    }

    // Dedicated Multi-Effect Presets
    suspend fun applyEffectPreset(preset: EffectPreset) {
        dspEngine.updateEffects {
            preset.effectsState.copy(activeEffectPresetId = preset.id)
        }
        settingsRepository.saveEffectsSnapshot(dspEngine.effectsState.value)
    }

    suspend fun saveCurrentEffectsAsPreset(name: String): EffectPreset {
        val saved = presetRepository.saveCustomEffectPreset(name, effectsState.value)
        dspEngine.updateEffects { it.copy(activeEffectPresetId = saved.id) }
        settingsRepository.saveEffectsSnapshot(dspEngine.effectsState.value)
        return saved
    }

    suspend fun updateExistingEffectPreset(presetId: String): EffectPreset? {
        val updated = presetRepository.updateCustomEffectPreset(presetId, effectsState.value)
            ?: return null
        dspEngine.updateEffects { it.copy(activeEffectPresetId = updated.id) }
        settingsRepository.saveEffectsSnapshot(dspEngine.effectsState.value)
        return updated
    }

    suspend fun renameCustomEffectPreset(presetId: String, newName: String) {
        presetRepository.renameCustomEffectPreset(presetId, newName)
    }

    suspend fun duplicateEffectPreset(sourceId: String): EffectPreset? {
        val copy = presetRepository.duplicateEffectPreset(sourceId) ?: return null
        dspEngine.updateEffects { copy.effectsState.copy(activeEffectPresetId = copy.id) }
        settingsRepository.saveEffectsSnapshot(dspEngine.effectsState.value)
        return copy
    }

    suspend fun exportEffectPresetJson(presetId: String): String? =
        presetRepository.exportEffectPresetJson(presetId)

    suspend fun importEffectPresetJson(rawJson: String): Result<EffectPreset> {
        val res = presetRepository.importEffectPresetJson(rawJson)
        res.onSuccess { applyEffectPreset(it) }
        return res
    }

    suspend fun deleteCustomEffectPreset(presetId: String) {
        presetRepository.deleteCustomEffectPreset(presetId)
        if (effectsState.value.activeEffectPresetId == presetId) {
            updateAndPersistEffects { it.copy(activeEffectPresetId = null) }
        }
    }

    // -------------------------------------------------------------------------
    // Native Auralis Visualization Engine & Dual-Mode Oscilloscope Actions
    // -------------------------------------------------------------------------

    fun setUiForegroundActive(active: Boolean) {
        val changed = synchronized(surfaceLock) {
            if (uiForegroundActive == active) return@synchronized false
            uiForegroundActive = active
            syncVisualizerTapStateLocked()
            true
        }
        if (changed) {
            restartAutoSwitchLoop()
        }
    }

    fun setVisualizerSurfaceActive(surfaceToken: String, active: Boolean) {
        synchronized(surfaceLock) {
            val changed = if (active) activeVisualizerSurfaces.add(surfaceToken)
            else activeVisualizerSurfaces.remove(surfaceToken)
            if (changed) {
                syncVisualizerTapStateLocked()
            }
        }
    }

    fun setSpectrumConsumerActive(consumerToken: String, active: Boolean) {
        synchronized(surfaceLock) {
            val changed = if (active) activeSpectrumConsumers.add(consumerToken)
            else activeSpectrumConsumers.remove(consumerToken)
            if (changed) {
                syncVisualizerTapStateLocked()
            }
        }
    }

    fun sampleSpectrumBars(outBands: FloatArray): Boolean =
        visualizerEngine.sampleLogSpectrumBars(outBands)

    private fun syncVisualizerTapState() {
        synchronized(surfaceLock) {
            syncVisualizerTapStateLocked()
        }
    }

    private fun syncVisualizerTapStateLocked() {
        val foreground = uiForegroundActive
        val visEnabled = visualizerEngine.visualizerState.value.enabled
        val spectrumActive = foreground && activeSpectrumConsumers.isNotEmpty()
        (visualizerEngine as? AuralisVisualizerEngine)?.spectrumConsumerActive = spectrumActive
        dspEngine.visualizerTapAudioProcessor.tapEnabled =
            foreground && ((visEnabled && activeVisualizerSurfaces.isNotEmpty()) || spectrumActive)
    }

    suspend fun setVisualizerEnabled(enabled: Boolean) {
        visualizerEngine.setEnabled(enabled)
        syncVisualizerTapState()
        restartAutoSwitchLoop()
        persistVisualizerState(immediate = true)
    }

    suspend fun setVisualizerFullScreen(fullScreen: Boolean) {
        visualizerEngine.setFullScreen(fullScreen)
    }

    suspend fun selectVisualization(visualizationId: String) {
        visualizerEngine.selectVisualization(visualizationId)
        syncVisualizerTapState()
        restartAutoSwitchLoop()
        persistVisualizerState(immediate = true)
    }

    suspend fun nextVisualization(categoryFilter: VisualizationCategory? = null) {
        val state = visualizerEngine.visualizerState.value
        if (categoryFilter == null && (state.visualizationQueue.isNotEmpty() || state.activePlaylistId != null || state.autoSwitchConfig.shuffle)) {
            advanceSmartVisualization()
        } else {
            visualizerEngine.nextVisualization(categoryFilter)
            syncVisualizerTapState()
            restartAutoSwitchLoop()
            persistVisualizerState(immediate = true)
        }
    }

    suspend fun previousVisualization(categoryFilter: VisualizationCategory? = null) {
        visualizerEngine.previousVisualization(categoryFilter)
        syncVisualizerTapState()
        restartAutoSwitchLoop()
        persistVisualizerState(immediate = true)
    }

    suspend fun advanceSmartVisualization() {
        val v = visualizerEngine.visualizerState.value
        val activePlaylist = v.activePlaylistId?.let { id -> v.playlists.firstOrNull { it.id == id } }
            ?: v.autoSwitchConfig.playlistId?.let { id -> v.playlists.firstOrNull { it.id == id } }
        val (nextId, remainingQueue) = VisualizationRegistry.resolveNextSmartVisualization(
            currentId = v.activeVisualizationId,
            queueIds = v.visualizationQueue,
            activePlaylist = activePlaylist,
            categoryFilter = v.autoSwitchConfig.categoryFilter,
            shuffle = v.autoSwitchConfig.shuffle,
            recentIds = v.recentVisualizationIds,
            avoidRecent = v.autoSwitchConfig.avoidRecentRepeats
        )
        if (v.visualizationQueue.isNotEmpty()) {
            visualizerEngine.setVisualizationQueue(remainingQueue)
        }
        visualizerEngine.selectVisualization(nextId)
        syncVisualizerTapState()
        restartAutoSwitchLoop()
        persistVisualizerState(immediate = true)
    }

    suspend fun setPerformanceMode(mode: VisualizationPerformanceMode) {
        visualizerEngine.updatePerformanceMode(mode)
        persistVisualizerState(immediate = true)
    }

    suspend fun updateAutoSwitchConfig(config: VisualizationAutoSwitchConfig) {
        visualizerEngine.updateAutoSwitchConfig(config)
        restartAutoSwitchLoop()
        persistVisualizerState(immediate = true)
    }

    suspend fun enqueueVisualization(visualizationId: String, playNext: Boolean = false) {
        if (!VisualizationRegistry.isKnownId(visualizationId)) return
        val current = visualizerEngine.visualizerState.value.visualizationQueue
        val updated = if (playNext) {
            listOf(visualizationId) + current
        } else {
            current + visualizationId
        }.take(64)
        visualizerEngine.setVisualizationQueue(updated)
        visualizerEngine.setPresetStatusMessage(
            if (playNext) "Added next to Visual Queue." else "Added to Visual Queue."
        )
        persistVisualizerState(immediate = true)
    }

    suspend fun removeFromVisualizationQueue(index: Int) {
        val current = visualizerEngine.visualizerState.value.visualizationQueue
        if (index !in current.indices) return
        val updated = current.toMutableList().apply { removeAt(index) }
        visualizerEngine.setVisualizationQueue(updated)
        persistVisualizerState(immediate = true)
    }

    suspend fun clearVisualizationQueue() {
        visualizerEngine.setVisualizationQueue(emptyList())
        persistVisualizerState(immediate = true)
    }

    suspend fun selectVisualizationPlaylist(playlistId: String?) {
        val current = visualizerEngine.visualizerState.value
        val valid = playlistId?.takeIf { id -> current.playlists.any { it.id == id } }
        visualizerEngine.setVisualizationPlaylists(current.playlists, valid)
        if (valid != null) {
            val pl = current.playlists.firstOrNull { it.id == valid }
            val firstId = pl?.visualizationIds?.firstOrNull { VisualizationRegistry.isKnownId(it) }
            if (firstId != null) {
                visualizerEngine.selectVisualization(firstId)
                syncVisualizerTapState()
            }
        }
        restartAutoSwitchLoop()
        persistVisualizerState(immediate = true)
    }

    suspend fun createVisualizationPlaylist(name: String, initialIds: List<String> = emptyList()) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        val current = visualizerEngine.visualizerState.value
        val validIds = initialIds.filter { VisualizationRegistry.isKnownId(it) }.distinct()
        val newPlaylist = VisualizationPlaylist(
            id = "vpl_custom_${UUID.randomUUID().toString().take(8)}",
            name = trimmed,
            description = "Custom visualization collection",
            visualizationIds = if (validIds.isNotEmpty()) validIds else listOf(current.activeVisualizationId),
            isBuiltIn = false
        )
        visualizerEngine.setVisualizationPlaylists(current.playlists + newPlaylist, newPlaylist.id)
        persistVisualizerState(immediate = true)
    }

    suspend fun addVisualizationToPlaylist(playlistId: String, visualizationId: String) {
        if (!VisualizationRegistry.isKnownId(visualizationId)) return
        val current = visualizerEngine.visualizerState.value
        val updated = current.playlists.map { pl ->
            if (pl.id == playlistId && !pl.isBuiltIn && visualizationId !in pl.visualizationIds) {
                pl.copy(visualizationIds = pl.visualizationIds + visualizationId)
            } else pl
        }
        visualizerEngine.setVisualizationPlaylists(updated, current.activePlaylistId)
        persistVisualizerState(immediate = true)
    }

    suspend fun removeVisualizationFromPlaylist(playlistId: String, visualizationId: String) {
        val current = visualizerEngine.visualizerState.value
        val updated = current.playlists.map { pl ->
            if (pl.id == playlistId && !pl.isBuiltIn) {
                pl.copy(visualizationIds = pl.visualizationIds.filterNot { it == visualizationId })
            } else pl
        }
        visualizerEngine.setVisualizationPlaylists(updated, current.activePlaylistId)
        persistVisualizerState(immediate = true)
    }

    suspend fun deleteVisualizationPlaylist(playlistId: String) {
        val current = visualizerEngine.visualizerState.value
        val target = current.playlists.firstOrNull { it.id == playlistId } ?: return
        if (target.isBuiltIn) return
        val remaining = current.playlists.filterNot { it.id == playlistId }
        val nextActive = if (current.activePlaylistId == playlistId) null else current.activePlaylistId
        visualizerEngine.setVisualizationPlaylists(remaining, nextActive)
        persistVisualizerState(immediate = true)
    }

    private fun restartAutoSwitchLoop() {
        autoSwitchJob?.cancel()
        if (!uiForegroundActive) return
        val cfg = visualizerEngine.visualizerState.value.autoSwitchConfig
        val enabled = visualizerEngine.visualizerState.value.enabled
        if (!enabled || !cfg.isEnabled || cfg.interval.intervalMs <= 0L) return
        autoSwitchJob = repoScope.launch {
            var accumulatedMs = 0L
            val stepMs = 500L
            while (isActive) {
                delay(stepMs)
                val latestVis = visualizerEngine.visualizerState.value
                val latestCfg = latestVis.autoSwitchConfig
                if (!latestVis.enabled || !latestCfg.isEnabled) break
                if (latestVis.visualizationMode != VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
                    continue
                }
                val playing = playbackController.playbackState.value.isPlaying
                if (latestCfg.pauseWhenAudioPaused && !playing) {
                    continue
                }
                if (!isVisualizerSurfaceActive) {
                    continue
                }
                accumulatedMs += stepMs
                if (accumulatedMs >= latestCfg.interval.intervalMs) {
                    accumulatedMs = 0L
                    advanceSmartVisualization()
                }
            }
        }
    }

    suspend fun updateVisualizationConfig(config: VisualizationConfig) {
        visualizerEngine.updateVisualizationConfig(config)
        persistVisualizerState(immediate = false)
    }

    suspend fun resetActiveVisualizationConfig() {
        val activeId = visualizerEngine.visualizerState.value.activeVisualizationId
        val defaultCfg = VisualizationRegistry.findDescriptor(activeId)?.defaultConfig ?: VisualizationConfig()
        visualizerEngine.updateVisualizationConfig(defaultCfg)
        persistVisualizerState(immediate = true)
    }

    suspend fun toggleFavoriteVisualization(visualizationId: String) {
        val current = visualizerEngine.visualizerState.value.favoriteVisualizationIds
        val updated = if (visualizationId in current) current - visualizationId else current + visualizationId
        visualizerEngine.updateFavoriteVisualizations(updated)
        persistVisualizerState(immediate = true)
    }

    suspend fun applyVisualPreset(preset: VisualPreset) {
        visualizerEngine.applyVisualPreset(preset)
        visualizerEngine.setPresetStatusMessage("Applied preset '${preset.name}'.")
        syncVisualizerTapState()
        restartAutoSwitchLoop()
        persistVisualizerState(immediate = true)
    }

    suspend fun saveCurrentAsVisualPreset(name: String): VisualPreset {
        val state = visualizerEngine.visualizerState.value
        val saved = visualPresetRepository.saveCustomPreset(
            name = name,
            visualizationId = state.activeVisualizationId,
            config = state.activeConfig
        )
        visualizerEngine.applyVisualPreset(saved)
        visualizerEngine.setPresetStatusMessage("Saved preset '${saved.name}'.")
        persistVisualizerState(immediate = true)
        return saved
    }

    suspend fun duplicateVisualPreset(presetId: String): VisualPreset? {
        val copy = visualPresetRepository.duplicatePreset(presetId) ?: return null
        visualizerEngine.applyVisualPreset(copy)
        visualizerEngine.setPresetStatusMessage("Duplicated as '${copy.name}'.")
        persistVisualizerState(immediate = true)
        return copy
    }

    suspend fun renameVisualPreset(presetId: String, newName: String) {
        if (visualPresetRepository.renameCustomPreset(presetId, newName)) {
            if (visualizerEngine.visualizerState.value.activePresetId == presetId) {
                visualizerEngine.setPresetStatusMessage("Renamed preset to '$newName'.")
            }
        }
    }

    suspend fun deleteVisualPreset(presetId: String) {
        if (visualPresetRepository.deleteCustomPreset(presetId)) {
            if (visualizerEngine.visualizerState.value.activePresetId == presetId) {
                visualizerEngine.clearActivePresetMarker()
            }
            visualizerEngine.setPresetStatusMessage("Deleted custom preset.")
        }
    }

    suspend fun exportVisualPresetJson(presetId: String): String? =
        visualPresetRepository.exportPresetJson(presetId)

    suspend fun importVisualPresetJson(rawJson: String): Result<VisualPreset> {
        val result = visualPresetRepository.importPresetJson(rawJson)
        result.fold(
            onSuccess = { preset ->
                visualizerEngine.applyVisualPreset(preset)
                visualizerEngine.setPresetStatusMessage("Imported preset '${preset.name}'.")
                persistVisualizerState(immediate = true)
            },
            onFailure = { err ->
                visualizerEngine.setPresetStatusMessage("Import failed: ${err.message ?: "Invalid preset JSON"}")
            }
        )
        return result
    }

    suspend fun clearVisualPresetStatus() {
        visualizerEngine.setPresetStatusMessage(null)
    }

    suspend fun updateVisualizerSensitivity(audio: Float, beat: Float) {
        visualizerEngine.updateSensitivity(audio, beat)
        persistVisualizerState(immediate = false)
    }

    suspend fun updateVisualizerBrightness(brightness: Float) {
        visualizerEngine.updateBrightness(brightness)
        persistVisualizerState(immediate = false)
    }

    suspend fun updateVisualizerTargetFps(fps: Int) {
        visualizerEngine.updateTargetFps(fps)
        persistVisualizerState(immediate = false)
    }

    suspend fun updateVisualizerQuality(quality: VisualizerQuality) {
        visualizerEngine.updateQuality(quality)
        persistVisualizerState(immediate = true)
    }

    suspend fun updateVisualizerDelayMs(delayMs: Int) {
        visualizerEngine.updateDelayMs(delayMs)
        persistVisualizerState(immediate = false)
    }

    suspend fun setVisualizationMode(mode: VisualizationEngineMode) {
        visualizerEngine.setVisualizationMode(mode)
        syncVisualizerTapState()
        persistVisualizerState(immediate = true)
    }

    suspend fun updateOscilloscopeSettings(settings: OscilloscopeSettings) {
        visualizerEngine.updateOscilloscopeSettings(settings)
        persistVisualizerState(immediate = false)
    }

    suspend fun resetOscilloscopeSettings() {
        visualizerEngine.updateOscilloscopeSettings(OscilloscopeSettings())
        persistVisualizerState(immediate = true)
    }

    // --- Isolated Laser Show Actions ---
    suspend fun updateLaserShowSettings(settings: LaserShowSettings) {
        visualizerEngine.updateLaserShowSettings(settings)
        persistLaserShowState(immediate = false, includePresets = false)
    }

    suspend fun setLaserShowOperatingMode(mode: LaserShowOperatingMode) {
        visualizerEngine.setLaserShowOperatingMode(mode)
        persistLaserShowState(immediate = true, includePresets = false)
    }

    suspend fun selectLaserShowScene(scene: LaserShowSceneType) {
        visualizerEngine.selectLaserShowScene(scene)
        persistLaserShowState(immediate = true, includePresets = false)
    }

    suspend fun triggerNextLaserShowScene() {
        visualizerEngine.triggerNextLaserShowScene()
        persistLaserShowState(immediate = true, includePresets = false)
    }

    suspend fun selectLaserShowBeamStyle(style: LaserShowBeamStyle) {
        visualizerEngine.selectLaserShowBeamStyle(style)
        persistLaserShowState(immediate = true, includePresets = false)
    }

    suspend fun resetLaserShowSettings() {
        visualizerEngine.resetLaserShowSettings()
        persistLaserShowState(immediate = true, includePresets = false)
    }

    suspend fun applyLaserShowPreset(preset: LaserShowPreset) {
        visualizerEngine.applyLaserShowPreset(preset)
        persistLaserShowState(immediate = true, includePresets = false)
    }

    suspend fun saveCustomLaserShowPreset(name: String) {
        visualizerEngine.saveCustomLaserShowPreset(name)
        persistLaserShowState(immediate = true, includePresets = true)
    }

    suspend fun renameCustomLaserShowPreset(presetId: String, newName: String) {
        visualizerEngine.renameCustomLaserShowPreset(presetId, newName)
        persistLaserShowState(immediate = true, includePresets = true)
    }

    suspend fun duplicateLaserShowPreset(presetId: String) {
        visualizerEngine.duplicateLaserShowPreset(presetId)
        persistLaserShowState(immediate = true, includePresets = true)
    }

    suspend fun deleteCustomLaserShowPreset(presetId: String) {
        visualizerEngine.deleteCustomLaserShowPreset(presetId)
        persistLaserShowState(immediate = true, includePresets = true)
    }

    suspend fun clearLaserShowPresetStatus() {
        visualizerEngine.clearLaserShowPresetStatus()
    }

    private fun persistLaserShowState(immediate: Boolean, includePresets: Boolean) {
        laserShowPersistJob?.cancel()
        val writeLaser: suspend () -> Unit = {
            val ls = visualizerEngine.visualizerState.value.laserShowState
            settingsRepository.saveLaserShowSettings(ls.settings)
            settingsRepository.saveLaserShowActivePresetId(ls.activePresetId)
            if (includePresets) {
                settingsRepository.saveLaserShowCustomPresets(ls.presets.filter { !it.isBuiltIn })
            }
        }
        if (immediate) {
            laserShowPersistJob = repoScope.launch { writeLaser() }
        } else {
            laserShowPersistJob = repoScope.launch {
                delay(PERSIST_DEBOUNCE_MS)
                writeLaser()
            }
        }
    }

    fun onVisualizerTouchInput(nx: Float, ny: Float, isPressed: Boolean) {
        visualizerEngine.onTouchInput(nx, ny, isPressed)
    }

    private fun persistVisualizerState(immediate: Boolean = false) {
        visualizerPersistJob?.cancel()
        val writeSnapshot: suspend () -> Unit = {
            val v = visualizerEngine.visualizerState.value
            val configMap = if (v.visualizationMode == VisualizationEngineMode.AURALIS_VISUAL_ENGINE) {
                mapOf(v.activeVisualizationId to v.activeConfig)
            } else {
                emptyMap()
            }
            settingsRepository.saveVisualizerSettings(
                PersistedVisualizerSettings(
                    enabled = v.enabled,
                    targetFps = v.targetFps,
                    quality = v.quality,
                    brightness = v.brightness,
                    audioSensitivity = v.audioSensitivity,
                    beatSensitivity = v.beatDetectionSensitivity,
                    visualizationMode = v.visualizationMode,
                    oscilloscopeSettings = v.oscilloscopeSettings,
                    activeVisualizationId = v.activeVisualizationId,
                    perVisualizationConfigs = configMap,
                    favoriteVisualizationIds = v.favoriteVisualizationIds,
                    recentVisualizationIds = v.recentVisualizationIds,
                    visualizationQueue = v.visualizationQueue,
                    customPlaylists = v.playlists.filter { !it.isBuiltIn },
                    activePlaylistId = v.activePlaylistId,
                    autoSwitchConfig = v.autoSwitchConfig,
                    performanceMode = v.performanceMode,
                    visualizationDelayMs = v.visualizationDelayMs
                )
            )
        }
        if (immediate) {
            visualizerPersistJob = repoScope.launch { writeSnapshot() }
        } else {
            visualizerPersistJob = repoScope.launch {
                delay(PERSIST_DEBOUNCE_MS)
                writeSnapshot()
            }
        }
    }
}
