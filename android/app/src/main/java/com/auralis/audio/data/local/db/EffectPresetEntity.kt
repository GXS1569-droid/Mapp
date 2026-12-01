package com.auralis.audio.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "effect_presets")
data class EffectPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val isBuiltIn: Boolean,
    val updatedAtEpochMs: Long,
    val effectsSerialized: String
)
