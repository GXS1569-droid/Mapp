package com.auralis.audio.data.repository

import com.auralis.audio.data.local.db.EffectPresetDao
import com.auralis.audio.data.local.db.PresetDao
import com.auralis.audio.data.local.db.PresetMapper
import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.AudioPreset
import com.auralis.audio.domain.model.CompressorDetectorMode
import com.auralis.audio.domain.model.EffectPreset
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.GraphicEqBand
import com.auralis.audio.domain.model.ParametricEqBand
import com.auralis.audio.domain.model.ParametricFilterType
import com.auralis.audio.domain.model.ReverbPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class PresetRepository(
    private val presetDao: PresetDao,
    private val effectPresetDao: EffectPresetDao
) {
    val presets: Flow<List<AudioPreset>> = presetDao.observeAllPresets()
        .map { entities -> entities.map(PresetMapper::toDomain) }

    val effectPresets: Flow<List<EffectPreset>> = effectPresetDao.observeAllEffectPresets()
        .map { entities -> entities.map(PresetMapper::toEffectPresetDomain) }

    suspend fun ensureSeededDefaults() {
        val defaults = listOf(
            AudioPreset(
                id = "builtin_flat",
                name = "Reference Flat",
                isBuiltIn = true,
                updatedAtEpochMs = 0L,
                equalizerState = EqualizerState(enabled = false),
                effectsState = AudioEffectsState(effectsMasterEnabled = false)
            ),
            AudioPreset(
                id = "builtin_warm_studio",
                name = "Warm Studio",
                isBuiltIn = true,
                updatedAtEpochMs = 0L,
                equalizerState = EqualizerState(
                    enabled = true,
                    topology = EqualizerTopology.GRAPHIC,
                    preampDb = -1.5f,
                    bassDb = 1.5f,
                    trebleDb = 0.5f,
                    graphicBands = EqualizerState.TEN_BAND_FREQUENCIES_HZ.mapIndexed { idx, freq ->
                        val gain = when (idx) {
                            0 -> 2.5f
                            1 -> 2.0f
                            2 -> 1.0f
                            7 -> -0.5f
                            8 -> 1.0f
                            else -> 0f
                        }
                        GraphicEqBand(index = idx, centerFrequencyHz = freq, gainDb = gain)
                    }
                ),
                effectsState = AudioEffectsState(
                    effectsMasterEnabled = true,
                    crossfeedEnabled = true,
                    crossfeedAmount = 0.25f,
                    limiterEnabled = true
                )
            ),
            AudioPreset(
                id = "builtin_vocal_presence",
                name = "Parametric Vocal Focus",
                isBuiltIn = true,
                updatedAtEpochMs = 0L,
                equalizerState = EqualizerState(
                    enabled = true,
                    topology = EqualizerTopology.PARAMETRIC,
                    preampDb = -1.0f,
                    parametricBands = listOf(
                        ParametricEqBand("peq_1", true, 80f, -1.5f, 0.71f, ParametricFilterType.LOW_SHELF),
                        ParametricEqBand("peq_2", true, 260f, -1.0f, 1.3f, ParametricFilterType.PEAKING),
                        ParametricEqBand("peq_3", true, 2400f, 3.0f, 1.1f, ParametricFilterType.PEAKING),
                        ParametricEqBand("peq_4", true, 6500f, 1.5f, 1.6f, ParametricFilterType.PEAKING),
                        ParametricEqBand("peq_5", true, 12000f, 1.0f, 0.71f, ParametricFilterType.HIGH_SHELF)
                    )
                ),
                effectsState = AudioEffectsState(effectsMasterEnabled = false)
            ),
            AudioPreset(
                id = "builtin_bass_air",
                name = "Sub-Bass & Air",
                isBuiltIn = true,
                updatedAtEpochMs = 0L,
                equalizerState = EqualizerState(
                    enabled = true,
                    topology = EqualizerTopology.PARAMETRIC,
                    preampDb = -2.5f,
                    bassDb = 2.0f,
                    trebleDb = 1.5f,
                    parametricBands = listOf(
                        ParametricEqBand("peq_1", true, 55f, 3.5f, 0.8f, ParametricFilterType.LOW_SHELF),
                        ParametricEqBand("peq_2", true, 320f, -1.5f, 1.1f, ParametricFilterType.PEAKING),
                        ParametricEqBand("peq_3", true, 1000f, 0.0f, 1.0f, ParametricFilterType.PEAKING),
                        ParametricEqBand("peq_4", true, 4800f, 1.0f, 1.4f, ParametricFilterType.PEAKING),
                        ParametricEqBand("peq_5", true, 13000f, 2.5f, 0.71f, ParametricFilterType.HIGH_SHELF)
                    )
                ),
                effectsState = AudioEffectsState(effectsMasterEnabled = false)
            )
        )
        presetDao.insertAllIfAbsent(defaults.map(PresetMapper::toEntity))

        val effectDefaults = listOf(
            EffectPreset(
                id = "fx_builtin_bypass",
                name = "Reference Bypass",
                isBuiltIn = true,
                updatedAtEpochMs = 0L,
                effectsState = AudioEffectsState(
                    effectsMasterEnabled = false,
                    limiterEnabled = true,
                    limiterCeilingDb = -0.3f,
                    activeEffectPresetId = "fx_builtin_bypass"
                )
            ),
            EffectPreset(
                id = "fx_builtin_warm_lounge",
                name = "Warm Analog Lounge",
                isBuiltIn = true,
                updatedAtEpochMs = 0L,
                effectsState = AudioEffectsState(
                    effectsMasterEnabled = true,
                    preampDb = -1.0f,
                    bassBoostEnabled = true,
                    bassBoostStrength = 0.35f,
                    bassCenterFreqHz = 80f,
                    trebleBoostEnabled = true,
                    trebleBoostStrength = 0.2f,
                    trebleCenterFreqHz = 10500f,
                    compressorEnabled = true,
                    compressorThresholdDb = -16f,
                    compressorRatio = 2.2f,
                    compressorAttackMs = 18f,
                    compressorReleaseMs = 180f,
                    compressorKneeDb = 8f,
                    compressorMakeupGainDb = 1.5f,
                    compressorStereoLinked = true,
                    compressorDetectorMode = CompressorDetectorMode.RMS,
                    reverbEnabled = true,
                    reverbPreset = ReverbPreset.SMALL_ROOM,
                    reverbRoomSize = 0.32f,
                    reverbDecaySeconds = 0.9f,
                    reverbDamping = 0.55f,
                    reverbWetMix = 0.16f,
                    reverbDryLevel = 0.92f,
                    reverbPreDelayMs = 10f,
                    limiterEnabled = true,
                    limiterCeilingDb = -0.3f,
                    activeEffectPresetId = "fx_builtin_warm_lounge"
                )
            ),
            EffectPreset(
                id = "fx_builtin_concert_space",
                name = "Wide Concert Space",
                isBuiltIn = true,
                updatedAtEpochMs = 0L,
                effectsState = AudioEffectsState(
                    effectsMasterEnabled = true,
                    preampDb = -1.5f,
                    stereoWidenerEnabled = true,
                    stereoWidth = 1.4f,
                    reverbEnabled = true,
                    reverbPreset = ReverbPreset.CONCERT_HALL,
                    reverbRoomSize = 0.82f,
                    reverbDecaySeconds = 2.8f,
                    reverbDamping = 0.35f,
                    reverbWetMix = 0.32f,
                    reverbDryLevel = 0.85f,
                    reverbPreDelayMs = 26f,
                    limiterEnabled = true,
                    limiterCeilingDb = -0.5f,
                    activeEffectPresetId = "fx_builtin_concert_space"
                )
            ),
            EffectPreset(
                id = "fx_builtin_broadcast_punch",
                name = "Broadcast Punch",
                isBuiltIn = true,
                updatedAtEpochMs = 0L,
                effectsState = AudioEffectsState(
                    effectsMasterEnabled = true,
                    preampDb = 0f,
                    outputGainDb = 0f,
                    bassBoostEnabled = true,
                    bassBoostStrength = 0.25f,
                    trebleBoostEnabled = true,
                    trebleBoostStrength = 0.28f,
                    compressorEnabled = true,
                    compressorThresholdDb = -20f,
                    compressorRatio = 4.2f,
                    compressorAttackMs = 5f,
                    compressorReleaseMs = 110f,
                    compressorKneeDb = 4f,
                    compressorMakeupGainDb = 4.0f,
                    compressorStereoLinked = true,
                    compressorDetectorMode = CompressorDetectorMode.PEAK,
                    limiterEnabled = true,
                    limiterCeilingDb = -0.2f,
                    limiterReleaseMs = 35f,
                    activeEffectPresetId = "fx_builtin_broadcast_punch"
                )
            ),
            EffectPreset(
                id = "fx_builtin_late_night",
                name = "Late Night Crossfeed",
                isBuiltIn = true,
                updatedAtEpochMs = 0L,
                effectsState = AudioEffectsState(
                    effectsMasterEnabled = true,
                    crossfeedEnabled = true,
                    crossfeedAmount = 0.45f,
                    stereoWidenerEnabled = true,
                    stereoWidth = 0.9f,
                    compressorEnabled = true,
                    compressorThresholdDb = -24f,
                    compressorRatio = 3.2f,
                    compressorAttackMs = 12f,
                    compressorReleaseMs = 220f,
                    compressorKneeDb = 10f,
                    compressorMakeupGainDb = 3.0f,
                    compressorDetectorMode = CompressorDetectorMode.RMS,
                    limiterEnabled = true,
                    limiterCeilingDb = -1.0f,
                    activeEffectPresetId = "fx_builtin_late_night"
                )
            )
        )
        effectPresetDao.insertAllIfAbsent(effectDefaults.map(PresetMapper::toEffectPresetEntity))
    }

    suspend fun getPresetById(id: String): AudioPreset? =
        presetDao.getPresetById(id)?.let(PresetMapper::toDomain)

    suspend fun saveCustomPreset(
        name: String,
        equalizerState: EqualizerState,
        effectsState: AudioEffectsState
    ): AudioPreset {
        val preset = AudioPreset(
            id = "custom_${UUID.randomUUID()}",
            name = name.trim().ifEmpty { "Custom Preset" },
            isBuiltIn = false,
            updatedAtEpochMs = System.currentTimeMillis(),
            equalizerState = equalizerState,
            effectsState = effectsState
        )
        presetDao.upsertPreset(PresetMapper.toEntity(preset))
        return preset
    }

    suspend fun updateCustomPreset(
        existingId: String,
        equalizerState: EqualizerState,
        effectsState: AudioEffectsState
    ): AudioPreset? {
        val existing = presetDao.getPresetById(existingId) ?: return null
        if (existing.isBuiltIn) return null
        val updated = AudioPreset(
            id = existing.id,
            name = existing.name,
            isBuiltIn = false,
            updatedAtEpochMs = System.currentTimeMillis(),
            equalizerState = equalizerState.copy(activePresetId = existing.id),
            effectsState = effectsState
        )
        presetDao.upsertPreset(PresetMapper.toEntity(updated))
        return updated
    }

    suspend fun renameCustomPreset(id: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        presetDao.renameCustomPreset(id, trimmed, System.currentTimeMillis())
    }

    suspend fun duplicatePreset(sourceId: String): AudioPreset? {
        val source = presetDao.getPresetById(sourceId)?.let(PresetMapper::toDomain) ?: return null
        val newId = "custom_${UUID.randomUUID()}"
        val copy = AudioPreset(
            id = newId,
            name = "${source.name} (Copy)",
            isBuiltIn = false,
            updatedAtEpochMs = System.currentTimeMillis(),
            equalizerState = source.equalizerState.copy(activePresetId = newId),
            effectsState = source.effectsState
        )
        presetDao.upsertPreset(PresetMapper.toEntity(copy))
        return copy
    }

    suspend fun exportAudioPresetJson(id: String): String? {
        val preset = presetDao.getPresetById(id)?.let(PresetMapper::toDomain) ?: return null
        return PresetMapper.exportAudioPresetJson(preset)
    }

    suspend fun importAudioPresetJson(rawJson: String): Result<AudioPreset> = runCatching {
        val newId = "custom_${UUID.randomUUID()}"
        val imported = PresetMapper.importAudioPresetJson(rawJson, newId)
            ?: throw IllegalArgumentException("Invalid Auralis EQ preset JSON payload.")
        presetDao.upsertPreset(PresetMapper.toEntity(imported))
        imported
    }

    suspend fun deleteCustomPreset(id: String) {
        presetDao.deleteCustomPreset(id)
    }

    // Dedicated Effect Preset CRUD (Save, Edit/Update, Rename, Duplicate, Delete, Export/Import)

    suspend fun saveCustomEffectPreset(
        name: String,
        effectsState: AudioEffectsState
    ): EffectPreset {
        val id = "fx_custom_${UUID.randomUUID()}"
        val preset = EffectPreset(
            id = id,
            name = name.trim().ifEmpty { "Custom Effects" },
            isBuiltIn = false,
            updatedAtEpochMs = System.currentTimeMillis(),
            effectsState = effectsState.copy(activeEffectPresetId = id)
        )
        effectPresetDao.upsertEffectPreset(PresetMapper.toEffectPresetEntity(preset))
        return preset
    }

    suspend fun updateCustomEffectPreset(
        existingId: String,
        effectsState: AudioEffectsState
    ): EffectPreset? {
        val existing = effectPresetDao.getEffectPresetById(existingId) ?: return null
        if (existing.isBuiltIn) return null
        val updated = EffectPreset(
            id = existing.id,
            name = existing.name,
            isBuiltIn = false,
            updatedAtEpochMs = System.currentTimeMillis(),
            effectsState = effectsState.copy(activeEffectPresetId = existing.id)
        )
        effectPresetDao.upsertEffectPreset(PresetMapper.toEffectPresetEntity(updated))
        return updated
    }

    suspend fun renameCustomEffectPreset(id: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        effectPresetDao.renameCustomEffectPreset(id, trimmed, System.currentTimeMillis())
    }

    suspend fun duplicateEffectPreset(sourceId: String): EffectPreset? {
        val source = effectPresetDao.getEffectPresetById(sourceId)
            ?.let(PresetMapper::toEffectPresetDomain) ?: return null
        val newId = "fx_custom_${UUID.randomUUID()}"
        val copy = EffectPreset(
            id = newId,
            name = "${source.name} (Copy)",
            isBuiltIn = false,
            updatedAtEpochMs = System.currentTimeMillis(),
            effectsState = source.effectsState.copy(activeEffectPresetId = newId)
        )
        effectPresetDao.upsertEffectPreset(PresetMapper.toEffectPresetEntity(copy))
        return copy
    }

    suspend fun exportEffectPresetJson(id: String): String? {
        val preset = effectPresetDao.getEffectPresetById(id)
            ?.let(PresetMapper::toEffectPresetDomain) ?: return null
        return PresetMapper.exportEffectPresetJson(preset)
    }

    suspend fun importEffectPresetJson(rawJson: String): Result<EffectPreset> = runCatching {
        val newId = "fx_custom_${UUID.randomUUID()}"
        val imported = PresetMapper.importEffectPresetJson(rawJson, newId)
            ?: throw IllegalArgumentException("Invalid Auralis Effect preset JSON payload.")
        effectPresetDao.upsertEffectPreset(PresetMapper.toEffectPresetEntity(imported))
        imported
    }

    suspend fun deleteCustomEffectPreset(id: String) {
        effectPresetDao.deleteCustomEffectPreset(id)
    }
}
