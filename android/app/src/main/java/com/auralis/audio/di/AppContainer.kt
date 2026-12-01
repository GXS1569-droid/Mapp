package com.auralis.audio.di

import android.content.Context
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.artwork.OnlineArtworkRepository
import com.auralis.audio.data.local.db.AuralisDatabase
import com.auralis.audio.data.local.preferences.UserPreferencesDataStore
import com.auralis.audio.data.repository.AudioSessionRepository
import com.auralis.audio.data.repository.MilkDropPresetRepository
import com.auralis.audio.data.repository.MusicLibraryRepository
import com.auralis.audio.data.repository.PresetRepository
import com.auralis.audio.data.repository.SettingsRepository
import com.auralis.audio.dsp.AndroidDspEngine
import com.auralis.audio.dsp.DspEngine
import com.auralis.audio.playback.AndroidMedia3PlaybackController
import com.auralis.audio.playback.LocalMusicScanner
import com.auralis.audio.playback.PlaybackController
import com.auralis.audio.visualization.AuralisMilkDropEngine
import com.auralis.audio.visualization.MilkDropEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Manual dependency container keeping Auralis modular and enforcing clean layer boundaries
 * between UI, Media3 playback service, real-time PCM DSP, Album Artwork, OpenGL ES MilkDrop rendering,
 * and Room/DataStore persistence.
 */
class AppContainer(context: Context) {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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

    val milkDropEngine: MilkDropEngine = AuralisMilkDropEngine()
    val dspEngine: DspEngine = AndroidDspEngine(spectrumSink = milkDropEngine)
    val playbackController: PlaybackController = AndroidMedia3PlaybackController(
        context = context,
        dspEngine = dspEngine,
        artworkManager = artworkManager
    )

    val presetRepository: PresetRepository = PresetRepository(
        presetDao = database.presetDao(),
        effectPresetDao = database.effectPresetDao()
    )
    val milkDropPresetRepository: MilkDropPresetRepository = MilkDropPresetRepository(
        context = context,
        dao = database.milkDropPresetDao()
    )
    val audioSessionRepository: AudioSessionRepository = AudioSessionRepository(
        playbackController = playbackController,
        dspEngine = dspEngine,
        milkDropEngine = milkDropEngine,
        presetRepository = presetRepository,
        milkDropPresetRepository = milkDropPresetRepository,
        settingsRepository = settingsRepository
    )

    init {
        applicationScope.launch {
            presetRepository.ensureSeededDefaults()
            audioSessionRepository.restorePersistedEqualizer()
            audioSessionRepository.restorePersistedEffects()
            audioSessionRepository.restorePersistedVisualizer()
            audioSessionRepository.restorePersistedPlaybackParameters()
            musicLibraryRepository.restoreRecentlyPlayed()
            musicLibraryRepository.restoreSafTracks()
            if (LocalMusicScanner.hasAudioPermission(context)) {
                musicLibraryRepository.scanDeviceLibrary()
            }
        }
        applicationScope.launch {
            settingsRepository.settings
                .map { it.replayGainEnabled }
                .distinctUntilChanged()
                .collect { enabled ->
                    playbackController.setReplayGainEnabled(enabled)
                }
        }
        applicationScope.launch {
            playbackController.playbackState
                .map { it.currentTrack?.id }
                .distinctUntilChanged()
                .collect { trackId ->
                    if (!trackId.isNullOrBlank()) {
                        musicLibraryRepository.recordRecentlyPlayed(trackId)
                    }
                }
        }
    }
}
