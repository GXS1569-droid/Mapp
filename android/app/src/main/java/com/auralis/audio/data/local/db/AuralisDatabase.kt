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
        ShaderInputStateEntity::class,
        ShaderUserStateEntity::class
    ],
    version = 8,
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

        val MIGRATION_7_8_SQL_STATEMENTS: List<String> = listOf(
            "ALTER TABLE `local_shaders` ADD COLUMN `origin` TEXT NOT NULL DEFAULT 'LOCAL_IMPORT'",
            "ALTER TABLE `local_shaders` ADD COLUMN `contentHash` TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE `local_shaders` ADD COLUMN `sourceFilePath` TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE `local_shaders` ADD COLUMN `packageDirPath` TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE `local_shaders` ADD COLUMN `thumbnailPath` TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE `local_shaders` ADD COLUMN `dependenciesSerialized` TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE `local_shaders` ADD COLUMN `diagnosticsSerialized` TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE `local_shaders` ADD COLUMN `defaultTagsSerialized` TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE `local_shaders` ADD COLUMN `isFavorite` INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE `local_shaders` ADD COLUMN `userTagsSerialized` TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE `local_shaders` ADD COLUMN `userCategory` TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE `local_shaders` ADD COLUMN `lastUsedAtEpochMs` INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE `local_shaders` ADD COLUMN `passCount` INTEGER NOT NULL DEFAULT 1",
            "ALTER TABLE `local_shaders` ADD COLUMN `inputCount` INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE `local_shaders` ADD COLUMN `isAudioReactive` INTEGER NOT NULL DEFAULT 1",
            "ALTER TABLE `local_shaders` ADD COLUMN `usesFeedback` INTEGER NOT NULL DEFAULT 0",
            """
            CREATE TABLE IF NOT EXISTS `shader_user_states` (
                `shaderId` TEXT NOT NULL,
                `isFavorite` INTEGER NOT NULL,
                `userCategory` TEXT NOT NULL,
                `userTagsSerialized` TEXT NOT NULL,
                `lastUsedAtEpochMs` INTEGER NOT NULL,
                `thumbnailPath` TEXT NOT NULL,
                `thumbnailStatus` TEXT NOT NULL,
                `isAvailable` INTEGER NOT NULL,
                `updatedAtEpochMs` INTEGER NOT NULL,
                PRIMARY KEY(`shaderId`)
            )
            """.trimIndent()
        )

        /**
         * Explicit non-destructive migration from v7 -> v8 adding unified shader library storage
         * columns to `local_shaders` and creating `shader_user_states` while preserving all
         * music library, playlist, artwork, preset, and existing local shader records.
         */
        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (statement in MIGRATION_7_8_SQL_STATEMENTS) {
                    db.execSQL(statement)
                }
            }
        }

        fun create(context: Context): AuralisDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AuralisDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                .build()
    }
}
