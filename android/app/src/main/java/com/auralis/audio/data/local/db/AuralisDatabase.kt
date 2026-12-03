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
        AlbumArtworkEntity::class,
        LocalShaderEntity::class,
        ShaderInputStateEntity::class
    ],
    version = 7,
    exportSchema = true
)
abstract class AuralisDatabase : RoomDatabase() {
    abstract fun presetDao(): PresetDao
    abstract fun effectPresetDao(): EffectPresetDao
    abstract fun libraryDao(): LibraryDao
    abstract fun localShaderDao(): LocalShaderDao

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

        /**
         * Explicit non-destructive migration from v6 -> v7 adding persistent local shader
         * definitions (`local_shaders`) and per-shader input parameter states (`shader_input_states`).
         */
        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_shaders` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `author` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `format` TEXT NOT NULL,
                        `license` TEXT NOT NULL,
                        `version` TEXT NOT NULL,
                        `rawSource` TEXT NOT NULL,
                        `compatibilityStatus` TEXT NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `shader_input_states` (
                        `shaderId` TEXT NOT NULL,
                        `serializedInputs` TEXT NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`shaderId`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun create(context: Context): AuralisDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AuralisDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_5_6, MIGRATION_6_7)
                .build()
    }
}
