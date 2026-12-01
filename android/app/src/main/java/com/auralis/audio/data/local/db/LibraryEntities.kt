package com.auralis.audio.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favorite_tracks")
data class FavoriteTrackEntity(
    @PrimaryKey val trackId: String,
    val addedAtEpochMs: Long
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val trackIdsSerialized: String,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "album_artwork_assignments")
data class AlbumArtworkEntity(
    @PrimaryKey val targetKey: String,
    val scope: String,
    val localFilePath: String,
    val sourceName: String,
    val attributionNote: String,
    val updatedAtEpochMs: Long
)
