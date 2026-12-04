package com.auralis.audio.data.repository

import com.auralis.audio.data.local.db.VisualPresetDao
import com.auralis.audio.data.local.db.VisualPresetEntity
import com.auralis.audio.domain.model.VisualPreset
import com.auralis.audio.domain.model.VisualPresetJsonCodec
import com.auralis.audio.domain.model.VisualPresetValidationResult
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.visualization.engine.VisualizationRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Repository owning built-in and user-created visual presets stored in Room, plus
 * schema-validated pure-Kotlin JSON import/export.
 */
class VisualPresetRepository(
    private val visualPresetDao: VisualPresetDao? = null
) {
    private val inMemoryPresets = MutableStateFlow(VisualizationRegistry.builtInPresets)

    val presets: Flow<List<VisualPreset>> = visualPresetDao?.observeAll()?.map { entities ->
        if (entities.isEmpty()) VisualizationRegistry.builtInPresets
        else entities.map { it.toDomain() }
    } ?: inMemoryPresets

    suspend fun ensureSeededDefaults() {
        val dao = visualPresetDao ?: return
        val existing = dao.getAllOnce().associateBy { it.id }
        val toSeed = VisualizationRegistry.builtInPresets.mapNotNull { builtIn ->
            if (existing.containsKey(builtIn.id)) null
            else VisualPresetEntity.fromDomain(builtIn)
        }
        if (toSeed.isNotEmpty()) {
            dao.upsertAll(toSeed)
        }
    }

    suspend fun saveCustomPreset(
        name: String,
        visualizationId: String,
        config: VisualizationConfig
    ): VisualPreset {
        val cleanName = name.trim().take(80).ifBlank { "Custom Visual Preset" }
        val now = System.currentTimeMillis()
        val preset = VisualPreset(
            id = "vp_${UUID.randomUUID().toString().take(12)}",
            name = cleanName,
            visualizationId = if (VisualizationRegistry.isKnownId(visualizationId)) {
                visualizationId
            } else {
                VisualizationRegistry.DEFAULT_VISUALIZATION_ID
            },
            config = config.sanitized(),
            isBuiltIn = false,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        if (visualPresetDao != null) {
            visualPresetDao.upsert(VisualPresetEntity.fromDomain(preset))
        } else {
            inMemoryPresets.value = listOf(preset) + inMemoryPresets.value
        }
        return preset
    }

    suspend fun updateCustomPreset(
        presetId: String,
        visualizationId: String,
        config: VisualizationConfig
    ): VisualPreset? {
        val existing = findPreset(presetId) ?: return null
        if (existing.isBuiltIn) return null
        val updated = existing.copy(
            visualizationId = visualizationId,
            config = config.sanitized(),
            updatedAtEpochMs = System.currentTimeMillis()
        )
        if (visualPresetDao != null) {
            visualPresetDao.upsert(VisualPresetEntity.fromDomain(updated))
        } else {
            inMemoryPresets.value = inMemoryPresets.value.map { if (it.id == presetId) updated else it }
        }
        return updated
    }

    suspend fun renameCustomPreset(presetId: String, newName: String): Boolean {
        val cleanName = newName.trim().take(80)
        if (cleanName.isBlank()) return false
        val existing = findPreset(presetId) ?: return false
        if (existing.isBuiltIn) return false
        val updated = existing.copy(name = cleanName, updatedAtEpochMs = System.currentTimeMillis())
        if (visualPresetDao != null) {
            visualPresetDao.upsert(VisualPresetEntity.fromDomain(updated))
        } else {
            inMemoryPresets.value = inMemoryPresets.value.map { if (it.id == presetId) updated else it }
        }
        return true
    }

    suspend fun duplicatePreset(sourceId: String): VisualPreset? {
        val src = findPreset(sourceId) ?: return null
        return saveCustomPreset(
            name = "${src.name} Copy",
            visualizationId = src.visualizationId,
            config = src.config
        )
    }

    suspend fun deleteCustomPreset(presetId: String): Boolean {
        val existing = findPreset(presetId) ?: return false
        if (existing.isBuiltIn) return false
        return if (visualPresetDao != null) {
            visualPresetDao.deleteCustomById(presetId) > 0
        } else {
            inMemoryPresets.value = inMemoryPresets.value.filterNot { it.id == presetId }
            true
        }
    }

    suspend fun exportPresetJson(presetId: String): String? {
        val preset = findPreset(presetId) ?: return null
        return VisualPresetJsonCodec.toJson(preset)
    }

    suspend fun importPresetJson(rawJson: String): Result<VisualPreset> {
        return when (
            val parsed = VisualPresetJsonCodec.fromJsonWithDescriptorLookup(
                rawJson = rawJson,
                descriptorLookup = { VisualizationRegistry.findDescriptor(it) }
            )
        ) {
            is VisualPresetValidationResult.Invalid -> Result.failure(IllegalArgumentException(parsed.error))
            is VisualPresetValidationResult.Valid -> {
                val saved = saveCustomPreset(
                    name = parsed.preset.name,
                    visualizationId = parsed.preset.visualizationId,
                    config = parsed.preset.config
                )
                Result.success(saved)
            }
        }
    }

    private suspend fun findPreset(id: String): VisualPreset? {
        return if (visualPresetDao != null) {
            visualPresetDao.findById(id)?.toDomain()
                ?: VisualizationRegistry.builtInPresets.firstOrNull { it.id == id }
        } else {
            inMemoryPresets.value.firstOrNull { it.id == id }
        }
    }
}
