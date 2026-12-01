package com.auralis.audio.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MilkDropPresetDao {
    @Query("SELECT * FROM milkdrop_presets ORDER BY isFavorite DESC, isBuiltIn DESC, collectionName ASC, name ASC")
    fun observeAll(): Flow<List<MilkDropPresetEntity>>

    @Query("SELECT * FROM milkdrop_presets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MilkDropPresetEntity?

    @Query("SELECT COUNT(*) FROM milkdrop_presets WHERE isBuiltIn = 1")
    suspend fun countBuiltIn(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MilkDropPresetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<MilkDropPresetEntity>)

    @Query("UPDATE milkdrop_presets SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("DELETE FROM milkdrop_presets WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustom(id: String)
}
