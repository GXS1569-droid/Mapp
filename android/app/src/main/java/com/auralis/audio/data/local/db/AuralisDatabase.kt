package com.auralis.audio.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PresetEntity::class,
        EffectPresetEntity::class,
        MilkDropPresetEntity::class,
        FavoriteTrackEntity::class,
        PlaylistEntity::class,
        AlbumArtworkEntity::class
    ],
    version = 5,
    exportSchema = true
)
abstract class AuralisDatabase : RoomDatabase() {
    abstract fun presetDao(): PresetDao
    abstract fun effectPresetDao(): EffectPresetDao
    abstract fun milkDropPresetDao(): MilkDropPresetDao
    abstract fun libraryDao(): LibraryDao

    companion object {
        private const val DATABASE_NAME = "auralis_audio.db"

        fun create(context: Context): AuralisDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AuralisDatabase::class.java,
                DATABASE_NAME
            )
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
