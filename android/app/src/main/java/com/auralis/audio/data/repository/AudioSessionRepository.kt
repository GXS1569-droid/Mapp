package com.auralis.audio.data.repository

import android.net.Uri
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
import com.auralis.audio.domain.model.IsfCompatibilityStatus
import com.auralis.audio.domain.model.IsfInputDefinition
import com.auralis.audio.domain.model.IsfInputType
import com.auralis.audio.domain.model.IsfInputValue
import com.auralis.audio.domain.model.OscilloscopeSettings
import com.auralis.audio.domain.model.ParametricEqBand
import com.auralis.audio.domain.model.ParametricFilterType
import com.auralis.audio.domain.model.PlaybackState
import com.auralis.audio.domain.model.RepeatMode
import com.auralis.audio.domain.model.ReverbPreset
import com.auralis.audio.domain.model.ShaderDefinition
import com.auralis.audio.domain.model.ShaderFormat
import com.auralis.audio.domain.model.ShaderImportOutcome
import com.auralis.audio.domain.model.ShaderLibraryEntry
import com.auralis.audio.domain.model.ShaderOrigin
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.domain.model.VisualizerState
import com.auralis.audio.dsp.AuralisEffectsAudioProcessor
import com.auralis.audio.dsp.AuralisEqAudioProcessor
import com.auralis.audio.dsp.DspEngine
import com.auralis.audio.playback.PlaybackController
import com.auralis.audio.visualization.AuralisVisualizerEngine
import com.auralis.audio.visualization.VisualizerEngine
import com.auralis.audio.visualization.shader.BuiltInIsfShaders
import com.auralis.audio.visualization.shader.BuiltInTestShaders
import com.auralis.audio.visualization.shader.UserImageTextureLoader
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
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
    private val shaderLibraryRepository: ShaderLibraryRepository = ShaderLibraryRepository()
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
    private var isfInputPersistJob: Job? = null

    private val userImageTextureLoader: UserImageTextureLoader?
        get() = (visualizerEngine as? AuralisVisualizerEngine)?.userImageTextureLoader

    private val surfaceLock = Any()
    private val activeVisualizerSurfaces = mutableSetOf<String>()
    private val isVisualizerSurfaceActive: Boolean
        get() = synchronized(surfaceLock) { activeVisualizerSurfaces.isNotEmpty() }

    @Volatile
    private var sessionPersistenceArmed: Boolean = false

    val playbackState: StateFlow<PlaybackState> = playbackController.playbackState
    val equalizerState: StateFlow<EqualizerState> = dspEngine.equalizerState
    val effectsState: StateFlow<AudioEffectsState> = dspEngine.effectsState
    val visualizerState: StateFlow<VisualizerState> = visualizerEngine.visualizerState

    val compositeVisualizerRenderer: GLSurfaceView.Renderer?
        get() = (visualizerEngine as? AuralisVisualizerEngine)?.compositeRenderer

    val isPlaybackEngineConnected: Boolean get() = playbackController.isEngineConnected
    val isNativeDspAttached: Boolean get() = dspEngine.isNativeDspAttached
    val eqDiagnostics: AuralisEqAudioProcessor.EqDiagnostics
        get() = dspEngine.eqAudioProcessor.getDiagnostics()
    val effectsDiagnostics: AuralisEffectsAudioProcessor.EffectsDiagnostics
        get() = dspEngine.effectsAudioProcessor.getDiagnostics()

    val shaderLibraryEntries: Flow<List<ShaderLibraryEntry>> = shaderLibraryRepository.libraryEntries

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
            shaderLibraryRepository.libraryEntries
                .catch { err -> safeLogW("Failed observing shader library", err) }
                .collect { entries ->
                    val availableMeta = entries
                        .filter { it.origin != ShaderOrigin.BUILT_IN || it.isAvailable }
                        .map { it.toShaderMetadata() }
                    visualizerEngine.updateAvailableShaders(availableMeta)
                }
        }
        repoScope.launch {
            var lastSavedStructure: PlaybackSessionStructure? = null
            var lastPositionSavedAtMs = 0L
            playbackController.playbackState
                .catch { err -> safeLogW("Failed observing playback session for persistence", err) }
                .collect { state ->
                    if (!sessionPersistenceArmed) {
                        if (state.queue.isEmpty()) return@collect
                        sessionPersistenceArmed = true
                    }
                    val structure = PlaybackSessionStructure(
                        queueIds = state.queue.map { it.id },
                        currentTrackId = state.currentTrack?.id,
                        repeatMode = state.repeatMode,
                        shuffleEnabled = state.shuffleEnabled,
                        isPlaying = state.isPlaying
                    )
                    val now = System.currentTimeMillis()
                    val structureChanged = structure != lastSavedStructure
                    val periodicPositionDue = state.isPlaying &&
                        state.queue.isNotEmpty() &&
                        (now - lastPositionSavedAtMs) >= POSITION_SAVE_INTERVAL_MS

                    if (structureChanged || periodicPositionDue) {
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
        val allMetadata = shaderLibraryRepository.getAllMetadataOnce()
        if (allMetadata.isNotEmpty()) {
            visualizerEngine.updateAvailableShaders(allMetadata)
        }
        val persisted = settingsRepository.loadVisualizerSettings()
        if (persisted != null) {
            visualizerEngine.restoreVisualizerSettings(
                enabled = persisted.enabled,
                targetFps = persisted.targetFps,
                quality = persisted.quality,
                brightness = persisted.brightness,
                audioSensitivity = persisted.audioSensitivity,
                beatSensitivity = persisted.beatSensitivity
            )
            val shadertoyDef = shaderLibraryRepository.resolveShaderById(persisted.activeShaderId)
                ?.takeIf { it.metadata.format == ShaderFormat.SHADERTOY_GLSL }
                ?: BuiltInTestShaders.defaultTestShader()
            val isfDef = shaderLibraryRepository.resolveShaderById(persisted.activeIsfShaderId)
                ?.takeIf { it.metadata.format == ShaderFormat.ISF_GLSL }
                ?: BuiltInIsfShaders.pulseGridIsfShader()

            visualizerEngine.restoreModeShaders(shadertoyDef, isfDef)
            visualizerEngine.restoreOscilloscopeState(
                mode = persisted.visualizationMode,
                settings = persisted.oscilloscopeSettings
            )
            applyPersistedIsfInputs(isfDef)
        } else {
            applyPersistedIsfInputs(BuiltInIsfShaders.pulseGridIsfShader())
        }
        syncVisualizerTapState()
    }

    private suspend fun applyPersistedIsfInputs(isfDef: ShaderDefinition) {
        val values = shaderLibraryRepository.loadInputValues(isfDef)
        values.values.filterIsInstance<IsfInputValue.ImageValue>().forEach { imageVal ->
            val uri = imageVal.uriString
            if (!uri.isNullOrBlank()) {
                userImageTextureLoader?.preloadUri(uri)
            }
        }
        visualizerEngine.setIsfInputValues(values)
    }

    suspend fun restorePersistedPlaybackParameters() {
        val (speed, pitch) = settingsRepository.loadPlaybackParameters()
        playbackController.setPlaybackParameters(speed, pitch)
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

    // Visualization actions (Shader Engine & Dual-Mode Oscilloscopes)
    fun setVisualizerSurfaceActive(surfaceToken: String, active: Boolean) {
        val changed = synchronized(surfaceLock) {
            if (active) activeVisualizerSurfaces.add(surfaceToken)
            else activeVisualizerSurfaces.remove(surfaceToken)
        }
        if (changed) {
            syncVisualizerTapState()
        }
    }

    private fun syncVisualizerTapState() {
        val visEnabled = visualizerEngine.visualizerState.value.enabled
        dspEngine.visualizerTapAudioProcessor.tapEnabled = visEnabled && isVisualizerSurfaceActive
    }

    suspend fun setVisualizerEnabled(enabled: Boolean) {
        visualizerEngine.setEnabled(enabled)
        syncVisualizerTapState()
        persistVisualizerState(immediate = true)
    }

    suspend fun setVisualizerFullScreen(fullScreen: Boolean) {
        visualizerEngine.setFullScreen(fullScreen)
    }

    suspend fun setActiveShader(definition: ShaderDefinition) {
        val targetMode = if (definition.metadata.format == ShaderFormat.ISF_GLSL) {
            VisualizationEngineMode.ISF_ENGINE
        } else {
            VisualizationEngineMode.SHADER_ENGINE
        }
        if (visualizerEngine.visualizerState.value.visualizationMode != targetMode) {
            visualizerEngine.setVisualizationMode(targetMode)
        }
        visualizerEngine.setActiveShader(definition)
        if (definition.metadata.format == ShaderFormat.ISF_GLSL) {
            applyPersistedIsfInputs(definition)
        }
        runCatching { shaderLibraryRepository.recordShaderUsed(definition.metadata.id) }
            .onFailure { safeLogW("Failed recording last-used timestamp for ${definition.metadata.id}", it) }
        syncVisualizerTapState()
        persistVisualizerState(immediate = true)
    }

    suspend fun selectBuiltInShader(shaderId: String) {
        selectShader(shaderId)
    }

    suspend fun selectShader(shaderId: String): Boolean {
        val entry = shaderLibraryRepository.resolveEntryById(shaderId)
        if (entry != null) {
            if (!entry.canActivateInVisualizer) {
                visualizerEngine.setImportStatusMessage(
                    "'${entry.name}' cannot be activated because its local source is missing or corrupted."
                )
                return false
            }
            setActiveShader(entry.definition)
            return true
        }
        val fallback = BuiltInTestShaders.findById(shaderId)
        setActiveShader(fallback)
        return true
    }

    suspend fun updateIsfInputValue(inputName: String, value: IsfInputValue) {
        val state = visualizerEngine.visualizerState.value
        val inputDef = state.activeIsfInputs.firstOrNull { it.name == inputName }
        val sanitized = sanitizeIsfInputValue(inputDef, value)
        if (sanitized is IsfInputValue.ImageValue && !sanitized.uriString.isNullOrBlank()) {
            val uriStr = sanitized.uriString
            if (uriStr != IsfInputValue.AUDIO_TEXTURE_URI && uriStr != IsfInputValue.NOISE_TEXTURE_URI) {
                runCatching { shaderLibraryRepository.tryTakePersistableReadPermission(Uri.parse(uriStr)) }
            }
            userImageTextureLoader?.preloadUri(uriStr)
        }
        val updated = state.isfInputValues.toMutableMap().apply { put(inputName, sanitized) }
        visualizerEngine.setIsfInputValues(updated)
        scheduleIsfInputPersist(state.activeIsfShaderId, updated)
    }

    suspend fun selectIsfImageUri(inputName: String, uri: Uri) {
        shaderLibraryRepository.tryTakePersistableReadPermission(uri)
        val displayName = shaderLibraryRepository.resolveImageDisplayName(uri) ?: "Image"
        val uriString = uri.toString()
        userImageTextureLoader?.preloadUri(uriString)
        updateIsfInputValue(
            inputName,
            IsfInputValue.ImageValue(uriString = uriString, displayName = displayName)
        )
    }

    suspend fun triggerIsfEvent(inputName: String) {
        val state = visualizerEngine.visualizerState.value
        val prev = (state.isfInputValues[inputName] as? IsfInputValue.EventValue)?.triggerCount ?: 0L
        val updated = state.isfInputValues.toMutableMap().apply {
            put(inputName, IsfInputValue.EventValue(triggerCount = prev + 1L))
        }
        visualizerEngine.setIsfInputValues(updated)
    }

    suspend fun resetIsfInputsToDefaults() {
        val state = visualizerEngine.visualizerState.value
        val isfDef = shaderLibraryRepository.resolveShaderById(state.activeIsfShaderId)
            ?: BuiltInIsfShaders.findById(state.activeIsfShaderId)
        val defaults = isfDef.resolvedIsfDocument()?.metadata?.defaultInputValues().orEmpty()
        visualizerEngine.setIsfInputValues(defaults)
        isfInputPersistJob?.cancel()
        shaderLibraryRepository.saveInputValues(isfDef.metadata.id, defaults)
    }

    suspend fun importShaderFromUri(uri: Uri): String {
        return shaderLibraryRepository.importShaderFromUri(uri).fold(
            onSuccess = { outcome ->
                val allMeta = shaderLibraryRepository.getAllMetadataOnce()
                if (allMeta.isNotEmpty()) {
                    visualizerEngine.updateAvailableShaders(allMeta)
                }
                val msg = when (outcome) {
                    is ShaderImportOutcome.Duplicate -> {
                        val existing = outcome.existingEntry
                        if (existing.compatibilityStatus != IsfCompatibilityStatus.UNSUPPORTED &&
                            existing.canActivateInVisualizer
                        ) {
                            setActiveShader(existing.definition)
                        }
                        "Already in library: '${existing.name}' (${existing.format.shortLabel})."
                    }
                    is ShaderImportOutcome.Imported -> {
                        val entry = outcome.entry
                        if (entry.compatibilityStatus == IsfCompatibilityStatus.UNSUPPORTED) {
                            "Imported '${entry.name}' (${entry.format.shortLabel}) with GLES 3.0 compatibility errors — review diagnostics in Details."
                        } else {
                            setActiveShader(entry.definition)
                            if (entry.compatibilityStatus == IsfCompatibilityStatus.COMPATIBLE_WITH_WARNINGS) {
                                "Imported '${entry.name}' (${entry.format.shortLabel}) with warnings."
                            } else {
                                "Imported '${entry.name}' (${entry.format.shortLabel})."
                            }
                        }
                    }
                }
                visualizerEngine.setImportStatusMessage(msg)
                msg
            },
            onFailure = { err ->
                val errMsg = "Shader import failed: ${err.message ?: "Malformed or unsupported shader file"}"
                visualizerEngine.setImportStatusMessage(errMsg)
                errMsg
            }
        )
    }

    suspend fun importIsfFromUri(uri: Uri) {
        importShaderFromUri(uri)
    }

    suspend fun deleteLocalShader(shaderId: String): Boolean {
        val wasActiveIsf = visualizerEngine.visualizerState.value.activeIsfShaderId == shaderId
        val wasActiveShadertoy = visualizerEngine.activeShadertoyId() == shaderId
        val wasCurrentActive = visualizerEngine.visualizerState.value.activeShaderId == shaderId

        val deleted = shaderLibraryRepository.deleteImportedShader(shaderId).getOrDefault(false)
        if (!deleted) return false

        val allMeta = shaderLibraryRepository.getAllMetadataOnce()
        if (allMeta.isNotEmpty()) {
            visualizerEngine.updateAvailableShaders(allMeta)
        }
        if (wasActiveIsf) {
            val fallbackIsf = BuiltInIsfShaders.pulseGridIsfShader()
            if (wasCurrentActive) {
                setActiveShader(fallbackIsf)
            } else {
                visualizerEngine.restoreModeShaders(
                    shadertoyDefinition = shaderLibraryRepository.resolveShaderById(visualizerEngine.activeShadertoyId())
                        ?: BuiltInTestShaders.defaultTestShader(),
                    isfDefinition = fallbackIsf
                )
                persistVisualizerState(immediate = true)
            }
        } else if (wasActiveShadertoy) {
            val fallbackSt = BuiltInTestShaders.defaultTestShader()
            if (wasCurrentActive) {
                setActiveShader(fallbackSt)
            } else {
                visualizerEngine.restoreModeShaders(
                    shadertoyDefinition = fallbackSt,
                    isfDefinition = shaderLibraryRepository.resolveShaderById(visualizerEngine.visualizerState.value.activeIsfShaderId)
                        ?: BuiltInIsfShaders.pulseGridIsfShader()
                )
                persistVisualizerState(immediate = true)
            }
        }
        return true
    }

    suspend fun toggleShaderFavorite(shaderId: String): Boolean =
        shaderLibraryRepository.toggleFavorite(shaderId)

    suspend fun addShaderTag(shaderId: String, tag: String) =
        shaderLibraryRepository.addUserTag(shaderId, tag)

    suspend fun removeShaderTag(shaderId: String, tag: String) =
        shaderLibraryRepository.removeUserTag(shaderId, tag)

    suspend fun setShaderCategory(shaderId: String, category: String?) =
        shaderLibraryRepository.setUserCategory(shaderId, category)

    suspend fun setBuiltInShaderAvailable(shaderId: String, available: Boolean) =
        shaderLibraryRepository.setBuiltInAvailable(shaderId, available)

    suspend fun restoreBuiltInShaders(): Int =
        shaderLibraryRepository.restoreBuiltInShaders()

    suspend fun clearIsfImportStatus() {
        visualizerEngine.setImportStatusMessage(null)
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

    suspend fun setVisualizationMode(mode: VisualizationEngineMode) {
        visualizerEngine.setVisualizationMode(mode)
        if (mode == VisualizationEngineMode.ISF_ENGINE) {
            val activeIsfId = visualizerEngine.visualizerState.value.activeIsfShaderId
            val isfDef = shaderLibraryRepository.resolveShaderById(activeIsfId)
                ?: BuiltInIsfShaders.findById(activeIsfId)
            applyPersistedIsfInputs(isfDef)
        }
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

    fun onVisualizerTouchInput(nx: Float, ny: Float, isPressed: Boolean) {
        visualizerEngine.onTouchInput(nx, ny, isPressed)
    }

    private fun scheduleIsfInputPersist(shaderId: String, values: Map<String, IsfInputValue>) {
        isfInputPersistJob?.cancel()
        isfInputPersistJob = repoScope.launch {
            delay(PERSIST_DEBOUNCE_MS)
            shaderLibraryRepository.saveInputValues(shaderId, values)
        }
    }

    private fun sanitizeIsfInputValue(
        def: IsfInputDefinition?,
        value: IsfInputValue
    ): IsfInputValue {
        if (def == null) return value
        return when {
            def.type == IsfInputType.FLOAT && value is IsfInputValue.FloatValue ->
                IsfInputValue.FloatValue(value.value.coerceIn(def.minFloat, def.maxFloat))
            def.type == IsfInputType.LONG && value is IsfInputValue.LongValue -> {
                val coerced = if (def.values.isNotEmpty()) {
                    if (value.value in def.values) value.value else def.values.first()
                } else {
                    value.value.coerceIn(def.minLong, def.maxLong)
                }
                IsfInputValue.LongValue(coerced)
            }
            def.type == IsfInputType.POINT_2D && value is IsfInputValue.Point2DValue ->
                IsfInputValue.Point2DValue(
                    x = value.x.coerceIn(def.minPointX, def.maxPointX),
                    y = value.y.coerceIn(def.minPointY, def.maxPointY)
                )
            def.type == IsfInputType.COLOR && value is IsfInputValue.ColorValue ->
                IsfInputValue.ColorValue(
                    r = value.r.coerceIn(0f, 1f),
                    g = value.g.coerceIn(0f, 1f),
                    b = value.b.coerceIn(0f, 1f),
                    a = value.a.coerceIn(0f, 1f)
                )
            else -> value
        }
    }

    private fun persistVisualizerState(immediate: Boolean = false) {
        visualizerPersistJob?.cancel()
        val writeSnapshot: suspend () -> Unit = {
            val v = visualizerEngine.visualizerState.value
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
                    activeShaderId = visualizerEngine.activeShadertoyId(),
                    activeIsfShaderId = v.activeIsfShaderId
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
