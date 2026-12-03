package com.auralis.audio.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.auralis.audio.domain.model.ShaderOrigin
import com.auralis.audio.domain.model.ShaderThumbnailStatus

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
    val updatedAtEpochMs: Long,
    @ColumnInfo(defaultValue = "'LOCAL_IMPORT'")
    val origin: String = ShaderOrigin.LOCAL_IMPORT.name,
    @ColumnInfo(defaultValue = "''")
    val contentHash: String = "",
    @ColumnInfo(defaultValue = "''")
    val sourceFilePath: String = "",
    @ColumnInfo(defaultValue = "''")
    val packageDirPath: String = "",
    @ColumnInfo(defaultValue = "''")
    val thumbnailPath: String = "",
    @ColumnInfo(defaultValue = "''")
    val dependenciesSerialized: String = "",
    @ColumnInfo(defaultValue = "''")
    val diagnosticsSerialized: String = "",
    @ColumnInfo(defaultValue = "''")
    val defaultTagsSerialized: String = "",
    @ColumnInfo(defaultValue = "0")
    val isFavorite: Boolean = false,
    @ColumnInfo(defaultValue = "''")
    val userTagsSerialized: String = "",
    @ColumnInfo(defaultValue = "''")
    val userCategory: String = "",
    @ColumnInfo(defaultValue = "0")
    val lastUsedAtEpochMs: Long = 0L,
    @ColumnInfo(defaultValue = "1")
    val passCount: Int = 1,
    @ColumnInfo(defaultValue = "0")
    val inputCount: Int = 0,
    @ColumnInfo(defaultValue = "1")
    val isAudioReactive: Boolean = true,
    @ColumnInfo(defaultValue = "0")
    val usesFeedback: Boolean = false
)

@Entity(tableName = "shader_input_states")
data class ShaderInputStateEntity(
    @PrimaryKey val shaderId: String,
    val serializedInputs: String,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "shader_user_states")
data class ShaderUserStateEntity(
    @PrimaryKey val shaderId: String,
    val isFavorite: Boolean = false,
    val userCategory: String = "",
    val userTagsSerialized: String = "",
    val lastUsedAtEpochMs: Long = 0L,
    val thumbnailPath: String = "",
    val thumbnailStatus: String = ShaderThumbnailStatus.NOT_GENERATED.name,
    val isAvailable: Boolean = true,
    val updatedAtEpochMs: Long = 0L
)
