package com.auralis.audio.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PresetDao {
    @Query("SELECT * FROM audio_presets ORDER BY isBuiltIn DESC, updatedAtEpochMs DESC")
    fun observeAllPresets(): Flow<List<PresetEntity>>

    @Query("SELECT * FROM audio_presets WHERE id = :id LIMIT 1")
    suspend fun getPresetById(id: String): PresetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreset(preset: PresetEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIfAbsent(presets: List<PresetEntity>)

    @Query("UPDATE audio_presets SET name = :newName, updatedAtEpochMs = :updatedAt WHERE id = :id AND isBuiltIn = 0")
    suspend fun renameCustomPreset(id: String, newName: String, updatedAt: Long)

    @Query("DELETE FROM audio_presets WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomPreset(id: String)
}
