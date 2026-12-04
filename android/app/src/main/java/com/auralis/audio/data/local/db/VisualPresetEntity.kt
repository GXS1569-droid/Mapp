package com.auralis.audio.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.auralis.audio.domain.model.VisualPreset
import com.auralis.audio.domain.model.VisualizationConfig

@Entity(tableName = "visual_presets")
data class VisualPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val visualizationId: String,
    val configSerialized: String,
    val isBuiltIn: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
) {
    fun toDomain(): VisualPreset = VisualPreset(
        id = id,
        name = name,
        visualizationId = visualizationId,
        config = VisualizationConfig.deserializeCompact(configSerialized) ?: VisualizationConfig(),
        isBuiltIn = isBuiltIn,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs
    )

    companion object {
        fun fromDomain(preset: VisualPreset): VisualPresetEntity = VisualPresetEntity(
            id = preset.id,
            name = preset.name,
            visualizationId = preset.visualizationId,
            configSerialized = preset.config.sanitized().serializeCompact(),
            isBuiltIn = preset.isBuiltIn,
            createdAtEpochMs = preset.createdAtEpochMs,
            updatedAtEpochMs = preset.updatedAtEpochMs
        )
    }
}
