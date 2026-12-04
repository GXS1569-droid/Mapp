package com.auralis.audio.di

import android.content.Context
import android.util.Log
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.artwork.OnlineArtworkRepository
import com.auralis.audio.data.local.db.AuralisDatabase
import com.auralis.audio.data.local.preferences.UserPreferencesDataStore
import com.auralis.audio.data.repository.AudioSessionRepository
import com.auralis.audio.data.repository.MusicLibraryRepository
import com.auralis.audio.data.repository.PresetRepository
import com.auralis.audio.data.repository.SettingsRepository
import com.auralis.audio.data.repository.UiProfileRepository
import com.auralis.audio.data.repository.VisualPresetRepository
import com.auralis.audio.dsp.AndroidDspEngine
import com.auralis.audio.dsp.DspEngine
import com.auralis.audio.playback.AndroidMedia3PlaybackController
import com.auralis.audio.playback.LocalMusicScanner
import com.auralis.audio.playback.PlaybackController
import com.auralis.audio.visualization.AuralisVisualizerEngine
import com.auralis.audio.visualization.VisualizerEngine
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Manual dependency container keeping Auralis modular and enforcing clean layer boundaries
 * between UI, Media3 playback service, real-time PCM DSP, Album Artwork, native OpenGL ES 3.0
 * visualization, and Room/DataStore persistence.
 */
class AppContainer(context: Context) {
    companion object {
        private const val TAG = "AuralisAppContainer"
    }

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Unhandled coroutine exception in AppContainer", throwable)
    }
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)

    private val database: AuralisDatabase = AuralisDatabase.create(context)
    private val preferencesDataStore: UserPreferencesDataStore = UserPreferencesDataStore(context)

    val settingsRepository: SettingsRepository = SettingsRepository(preferencesDataStore)
    val artworkManager: AlbumArtworkManager = AlbumArtworkManager(
        context = context,
        libraryDao = database.libraryDao()
    )
    val onlineArtworkRepository: OnlineArtworkRepository = OnlineArtworkRepository()
    val musicLibraryRepository: MusicLibraryRepository = MusicLibraryRepository(
        context = context,
        libraryDao = database.libraryDao(),
        artworkManager = artworkManager,
        onlineArtworkRepository = onlineArtworkRepository,
        settingsRepository = settingsRepository
    )

    val visualizerEngine: VisualizerEngine = AuralisVisualizerEngine()
    val dspEngine: DspEngine = AndroidDspEngine(spectrumSink = visualizerEngine)
    val playbackController: PlaybackController = AndroidMedia3PlaybackController(
        context = context,
        dspEngine = dspEngine,
        artworkManager = artworkManager
    )

    val presetRepository: PresetRepository = PresetRepository(
        presetDao = database.presetDao(),
        effectPresetDao = database.effectPresetDao()
    )

    val visualPresetRepository: VisualPresetRepository = VisualPresetRepository(
        visualPresetDao = database.visualPresetDao()
    )

    val uiProfileRepository: UiProfileRepository = UiProfileRepository(
        uiProfileDao = database.uiProfileDao(),
        settingsRepository = settingsRepository
    )

    val audioSessionRepository: AudioSessionRepository = AudioSessionRepository(
        playbackController = playbackController,
        dspEngine = dspEngine,
        visualizerEngine = visualizerEngine,
        presetRepository = presetRepository,
        settingsRepository = settingsRepository,
        visualPresetRepository = visualPresetRepository
    )

    init {
        applicationScope.launch {
            runCatching { presetRepository.ensureSeededDefaults() }
                .onFailure { Log.e(TAG, "Failed seeding EQ presets", it) }
            runCatching { visualPresetRepository.ensureSeededDefaults() }
                .onFailure { Log.e(TAG, "Failed seeding visual presets", it) }
            runCatching { uiProfileRepository.ensureSeededAndRestoreActive() }
                .onFailure { Log.e(TAG, "Failed seeding/restoring UI profiles", it) }
            runCatching { audioSessionRepository.restorePersistedEqualizer() }
                .onFailure { Log.e(TAG, "Failed restoring equalizer", it) }
            runCatching { audioSessionRepository.restorePersistedEffects() }
                .onFailure { Log.e(TAG, "Failed restoring effects", it) }
            runCatching { audioSessionRepository.restorePersistedVisualizer() }
                .onFailure { Log.e(TAG, "Failed restoring visualizer", it) }
            runCatching { audioSessionRepository.restorePersistedPlaybackParameters() }
                .onFailure { Log.e(TAG, "Failed restoring playback parameters", it) }
            runCatching { musicLibraryRepository.restoreRecentlyPlayed() }
                .onFailure { Log.e(TAG, "Failed restoring recently played", it) }
            runCatching { musicLibraryRepository.restoreSafTracks() }
                .onFailure { Log.e(TAG, "Failed restoring SAF tracks", it) }
            if (LocalMusicScanner.hasAudioPermission(context)) {
                runCatching { musicLibraryRepository.scanDeviceLibrary() }
                    .onFailure { Log.e(TAG, "Failed scanning device library", it) }
            }
            runCatching {
                val availableTracks = musicLibraryRepository.libraryState.first().tracks
                audioSessionRepository.restorePersistedQueue(availableTracks)
            }.onFailure { Log.e(TAG, "Failed restoring persisted playback queue", it) }
        }
        applicationScope.launch {
            settingsRepository.settings
                .map { it.replayGainEnabled }
                .distinctUntilChanged()
                .catch { Log.e(TAG, "Failed observing replayGain setting", it) }
                .collect { enabled ->
                    runCatching { playbackController.setReplayGainEnabled(enabled) }
                        .onFailure { Log.w(TAG, "Failed applying replayGain", it) }
                }
        }
        applicationScope.launch {
            playbackController.playbackState
                .map { it.currentTrack?.id }
                .distinctUntilChanged()
                .catch { Log.e(TAG, "Failed observing current track for history", it) }
                .collect { trackId ->
                    if (!trackId.isNullOrBlank()) {
                        runCatching { musicLibraryRepository.recordRecentlyPlayed(trackId) }
                            .onFailure { Log.w(TAG, "Failed recording recently played track $trackId", it) }
                    }
                }
        }
    }
}
