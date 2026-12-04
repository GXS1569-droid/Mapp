package com.auralis.audio.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VisualPresetDao {
    @Query("SELECT * FROM visual_presets ORDER BY isBuiltIn DESC, updatedAtEpochMs DESC, name ASC")
    fun observeAll(): Flow<List<VisualPresetEntity>>

    @Query("SELECT * FROM visual_presets ORDER BY isBuiltIn DESC, updatedAtEpochMs DESC, name ASC")
    suspend fun getAllOnce(): List<VisualPresetEntity>

    @Query("SELECT * FROM visual_presets WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): VisualPresetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: VisualPresetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<VisualPresetEntity>)

    @Query("DELETE FROM visual_presets WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomById(id: String): Int

    @Query("SELECT COUNT(*) FROM visual_presets WHERE isBuiltIn = 1")
    suspend fun countBuiltIns(): Int
}
