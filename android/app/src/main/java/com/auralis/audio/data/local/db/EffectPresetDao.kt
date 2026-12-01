package com.auralis.audio.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EffectPresetDao {
    @Query("SELECT * FROM effect_presets ORDER BY isBuiltIn DESC, updatedAtEpochMs DESC")
    fun observeAllEffectPresets(): Flow<List<EffectPresetEntity>>

    @Query("SELECT * FROM effect_presets WHERE id = :id LIMIT 1")
    suspend fun getEffectPresetById(id: String): EffectPresetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEffectPreset(preset: EffectPresetEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIfAbsent(presets: List<EffectPresetEntity>)

    @Query("UPDATE effect_presets SET name = :newName, updatedAtEpochMs = :updatedAt WHERE id = :id AND isBuiltIn = 0")
    suspend fun renameCustomEffectPreset(id: String, newName: String, updatedAt: Long)

    @Query("DELETE FROM effect_presets WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomEffectPreset(id: String)
}
