package com.auralis.audio.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {

    @Query("SELECT trackId FROM favorite_tracks ORDER BY addedAtEpochMs DESC")
    fun observeFavoriteTrackIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavorite(entity: FavoriteTrackEntity)

    @Query("DELETE FROM favorite_tracks WHERE trackId = :trackId")
    suspend fun deleteFavorite(trackId: String)

    @Query("SELECT * FROM playlists ORDER BY updatedAtEpochMs DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(entity: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)

    @Query("SELECT * FROM album_artwork_assignments")
    fun observeArtworkAssignments(): Flow<List<AlbumArtworkEntity>>

    @Query("SELECT * FROM album_artwork_assignments WHERE targetKey = :targetKey LIMIT 1")
    suspend fun getArtworkAssignment(targetKey: String): AlbumArtworkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArtworkAssignment(entity: AlbumArtworkEntity)

    @Query("DELETE FROM album_artwork_assignments WHERE targetKey = :targetKey")
    suspend fun deleteArtworkAssignment(targetKey: String)
}
