package com.auralis.audio.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalShaderDao {
    @Query("SELECT * FROM local_shaders ORDER BY updatedAtEpochMs DESC")
    fun observeAllLocalShaders(): Flow<List<LocalShaderEntity>>

    @Query("SELECT * FROM local_shaders ORDER BY updatedAtEpochMs DESC")
    suspend fun getAllLocalShadersOnce(): List<LocalShaderEntity>

    @Query("SELECT * FROM local_shaders WHERE id = :id LIMIT 1")
    suspend fun getLocalShaderById(id: String): LocalShaderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocalShader(entity: LocalShaderEntity)

    @Query("DELETE FROM local_shaders WHERE id = :id")
    suspend fun deleteLocalShader(id: String)

    @Query("SELECT * FROM shader_input_states WHERE shaderId = :shaderId LIMIT 1")
    suspend fun getInputState(shaderId: String): ShaderInputStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInputState(entity: ShaderInputStateEntity)

    @Query("DELETE FROM shader_input_states WHERE shaderId = :shaderId")
    suspend fun deleteInputState(shaderId: String)
}
