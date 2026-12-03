package com.auralis.audio.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PresetEntity::class,
        EffectPresetEntity::class,
        FavoriteTrackEntity::class,
        PlaylistEntity::class,
        AlbumArtworkEntity::class
    ],
    version = 6,
    exportSchema = true
)
abstract class AuralisDatabase : RoomDatabase() {
    abstract fun presetDao(): PresetDao
    abstract fun effectPresetDao(): EffectPresetDao
    abstract fun libraryDao(): LibraryDao

    companion object {
        private const val DATABASE_NAME = "auralis_audio.db"

        /**
         * Non-destructive migration from v5 -> v6 removing the obsolete `milkdrop_presets` table
         * while preserving all EQ presets, audio effect presets, favorites, playlists, and artwork.
         */
        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `milkdrop_presets`")
            }
        }

        fun create(context: Context): AuralisDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AuralisDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_5_6)
                .build()
    }
}
