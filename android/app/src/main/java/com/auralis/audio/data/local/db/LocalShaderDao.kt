package com.auralis.audio.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalShaderDao {
    @Query("SELECT * FROM local_shaders ORDER BY createdAtEpochMs DESC, updatedAtEpochMs DESC")
    fun observeAllLocalShaders(): Flow<List<LocalShaderEntity>>

    @Query("SELECT * FROM local_shaders ORDER BY createdAtEpochMs DESC, updatedAtEpochMs DESC")
    suspend fun getAllLocalShadersOnce(): List<LocalShaderEntity>

    @Query("SELECT * FROM local_shaders WHERE id = :id LIMIT 1")
    suspend fun getLocalShaderById(id: String): LocalShaderEntity?

    @Query("SELECT * FROM local_shaders WHERE contentHash = :contentHash AND contentHash != '' LIMIT 1")
    suspend fun getLocalShaderByHash(contentHash: String): LocalShaderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocalShader(entity: LocalShaderEntity)

    @Query("DELETE FROM local_shaders WHERE id = :id")
    suspend fun deleteLocalShader(id: String): Int

    @Query("SELECT * FROM shader_input_states WHERE shaderId = :shaderId LIMIT 1")
    suspend fun getInputState(shaderId: String): ShaderInputStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInputState(entity: ShaderInputStateEntity)

    @Query("DELETE FROM shader_input_states WHERE shaderId = :shaderId")
    suspend fun deleteInputState(shaderId: String)

    @Query("SELECT * FROM shader_user_states")
    fun observeAllUserStates(): Flow<List<ShaderUserStateEntity>>

    @Query("SELECT * FROM shader_user_states")
    suspend fun getAllUserStatesOnce(): List<ShaderUserStateEntity>

    @Query("SELECT * FROM shader_user_states WHERE shaderId = :shaderId LIMIT 1")
    suspend fun getUserState(shaderId: String): ShaderUserStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUserState(entity: ShaderUserStateEntity)

    @Query("DELETE FROM shader_user_states WHERE shaderId = :shaderId")
    suspend fun deleteUserState(shaderId: String)

    @Query("UPDATE shader_user_states SET isAvailable = 1, updatedAtEpochMs = :updatedAtEpochMs WHERE isAvailable = 0")
    suspend fun restoreAllAvailableStates(updatedAtEpochMs: Long)
}
