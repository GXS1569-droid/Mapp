package com.auralis.audio.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface UiProfileDao {
    @Query("SELECT * FROM ui_profiles ORDER BY isBuiltIn DESC, updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<UiProfileEntity>>

    @Query("SELECT * FROM ui_profiles")
    suspend fun getAll(): List<UiProfileEntity>

    @Query("SELECT * FROM ui_profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): UiProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: UiProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<UiProfileEntity>)

    @Query("DELETE FROM ui_profiles WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomById(id: String)
}
