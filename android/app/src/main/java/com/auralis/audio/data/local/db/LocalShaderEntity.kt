package com.auralis.audio.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "local_shaders")
data class LocalShaderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val author: String,
    val description: String,
    val category: String,
    val format: String,
    val license: String,
    val version: String,
    val rawSource: String,
    val compatibilityStatus: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "shader_input_states")
data class ShaderInputStateEntity(
    @PrimaryKey val shaderId: String,
    val serializedInputs: String,
    val updatedAtEpochMs: Long
)
