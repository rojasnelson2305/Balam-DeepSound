package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.music.data.AllowedTrackEntity
import com.example.music.data.ExcludedFolderEntity
import com.example.music.data.ExcludedTrackEntity
import com.example.music.data.FavoriteTrackEntity
import com.example.music.data.MusicDao
import com.example.music.data.MusicTrackEntity
import com.example.music.data.OmittedFolderTrackEntity
import com.example.music.data.PlaylistEntity
import com.example.music.data.PlaylistItemEntity

@Database(
    entities = [
        ProcessedWavEntity::class,
        MusicTrackEntity::class,
        FavoriteTrackEntity::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        ExcludedFolderEntity::class,
        ExcludedTrackEntity::class,
        OmittedFolderTrackEntity::class,
        AllowedTrackEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class BalamDatabase : RoomDatabase() {
    abstract fun processedWavDao(): ProcessedWavDao
    abstract fun musicDao(): MusicDao

    companion object {
        @Volatile
        private var INSTANCE: BalamDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `music_tracks` (
                        `contentUri` TEXT NOT NULL,
                        `mediaId` INTEGER NOT NULL,
                        `filePath` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `folderPath` TEXT NOT NULL,
                        `folderName` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `album` TEXT NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `dateAddedSec` INTEGER NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `format` TEXT NOT NULL,
                        `albumId` INTEGER NOT NULL,
                        PRIMARY KEY(`contentUri`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `favorite_tracks` (
                        `contentUri` TEXT NOT NULL,
                        `addedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`contentUri`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `music_playlists` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `playlist_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `playlistId` INTEGER NOT NULL,
                        `trackUri` TEXT NOT NULL,
                        `position` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `excluded_folders` (
                        `folderPath` TEXT NOT NULL,
                        `excludedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`folderPath`)
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `excluded_tracks` (
                        `contentUri` TEXT NOT NULL,
                        `mediaId` INTEGER NOT NULL,
                        `filePath` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `folderName` TEXT NOT NULL,
                        `format` TEXT NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `excludedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`contentUri`)
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `excluded_folders` ADD COLUMN `folderName` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `excluded_folders` ADD COLUMN `includeSubfolders` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `excluded_folders` ADD COLUMN `audioCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `omitted_folder_tracks` (
                        `contentUri` TEXT NOT NULL,
                        `ownerFolderPath` TEXT NOT NULL,
                        `mediaId` INTEGER NOT NULL,
                        `filePath` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `folderPath` TEXT NOT NULL,
                        `folderName` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `album` TEXT NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `dateAddedSec` INTEGER NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `format` TEXT NOT NULL,
                        `albumId` INTEGER NOT NULL,
                        PRIMARY KEY(`contentUri`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `allowed_tracks` (
                        `contentUri` TEXT NOT NULL,
                        `mediaId` INTEGER NOT NULL,
                        `filePath` TEXT NOT NULL,
                        `parentFolderPath` TEXT NOT NULL,
                        `restoredAt` INTEGER NOT NULL,
                        PRIMARY KEY(`contentUri`)
                    )
                    """.trimIndent(),
                )
            }
        }

        fun getInstance(context: Context): BalamDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BalamDatabase::class.java,
                    "balam_deepsound.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
