package com.example

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.BalamDatabase
import com.example.music.data.EqPreset
import com.example.music.data.MediaStoreScanner
import com.example.music.data.MusicRepository
import com.example.music.data.MusicSortOrder
import com.example.music.data.MusicTrackEntity
import com.example.music.data.PlayerPreferences
import com.example.music.data.RepeatModeOption
import com.example.music.data.VisualizerStyle
import com.example.music.theme.PlayerThemePreset
import com.example.music.theme.buildPlayerColorScheme
import com.example.music.theme.colorToHex
import com.example.music.theme.hsvToColorArgb
import com.example.music.viewmodel.MusicPlayerViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MusicPlayerFeaturesTest {

    private fun sampleTracks(): List<MusicTrackEntity> = listOf(
        MusicTrackEntity(
            contentUri = "content://media/external/audio/media/1",
            mediaId = 1L,
            filePath = "/storage/emulated/0/Music/Rock/zeta_song.mp3",
            fileName = "zeta_song.mp3",
            folderPath = "/storage/emulated/0/Music/Rock",
            folderName = "Rock",
            title = "Zeta Nocturna",
            artist = "Banda Norte",
            album = "Horizonte",
            durationMs = 240_000L,
            dateAddedSec = 100L,
            sizeBytes = 5_000_000L,
            mimeType = "audio/mpeg",
            format = "MP3",
            albumId = 10L,
        ),
        MusicTrackEntity(
            contentUri = "content://media/external/audio/media/2",
            mediaId = 2L,
            filePath = "/storage/emulated/0/Music/Rock/alpha_track.flac",
            fileName = "alpha_track.flac",
            folderPath = "/storage/emulated/0/Music/Rock",
            folderName = "Rock",
            title = "Alpha Luz",
            artist = "Banda Norte",
            album = "Horizonte",
            durationMs = 180_000L,
            dateAddedSec = 300L,
            sizeBytes = 25_000_000L,
            mimeType = "audio/flac",
            format = "FLAC",
            albumId = 10L,
        ),
        MusicTrackEntity(
            contentUri = "content://media/external/audio/media/3",
            mediaId = 3L,
            filePath = "/storage/emulated/0/Download/eco_suave.wav",
            fileName = "eco_suave.wav",
            folderPath = "/storage/emulated/0/Download",
            folderName = "Download",
            title = "Eco Suave",
            artist = "Aurora",
            album = "Marea",
            durationMs = 310_000L,
            dateAddedSec = 200L,
            sizeBytes = 40_000_000L,
            mimeType = "audio/wav",
            format = "WAV",
            albumId = 20L,
        ),
    )

    @Test
    fun resolveFormat_supportsAllEightRequiredFormats() {
        assertEquals("MP3", MediaStoreScanner.resolveFormat("mp3", ""))
        assertEquals("WAV", MediaStoreScanner.resolveFormat("wav", ""))
        assertEquals("FLAC", MediaStoreScanner.resolveFormat("flac", ""))
        assertEquals("M4A", MediaStoreScanner.resolveFormat("m4a", ""))
        assertEquals("AAC", MediaStoreScanner.resolveFormat("aac", ""))
        assertEquals("OGG", MediaStoreScanner.resolveFormat("ogg", ""))
        assertEquals("OPUS", MediaStoreScanner.resolveFormat("opus", ""))
        assertEquals("WMA", MediaStoreScanner.resolveFormat("wma", ""))
        assertEquals("OPUS", MediaStoreScanner.resolveFormat("", "audio/opus"))
        assertEquals("WMA", MediaStoreScanner.resolveFormat("", "audio/x-ms-wma"))
        assertEquals(null, MediaStoreScanner.resolveFormat("txt", "text/plain"))
    }

    @Test
    fun searchSortAndGrouping_workAcrossMetadata() {
        val tracks = sampleTracks()

        assertEquals(
            listOf("Alpha Luz", "Eco Suave", "Zeta Nocturna"),
            MusicPlayerViewModel.sortTracks(tracks, MusicSortOrder.TITLE).map { it.title },
        )
        assertEquals(
            listOf("Eco Suave", "Alpha Luz", "Zeta Nocturna"),
            MusicPlayerViewModel.sortTracks(tracks, MusicSortOrder.ARTIST).map { it.title },
        )
        assertEquals(
            listOf("Alpha Luz", "Eco Suave", "Zeta Nocturna"),
            MusicPlayerViewModel.sortTracks(tracks, MusicSortOrder.DATE_ADDED).map { it.title },
        )
        assertEquals(
            listOf("Eco Suave", "Zeta Nocturna", "Alpha Luz"),
            MusicPlayerViewModel.sortTracks(tracks, MusicSortOrder.DURATION).map { it.title },
        )

        assertEquals(2, MusicPlayerViewModel.filterTracks(tracks, "Banda Norte").size)
        assertEquals(1, MusicPlayerViewModel.filterTracks(tracks, "eco_suave.wav").size)
        assertEquals(1, MusicPlayerViewModel.filterTracks(tracks, "Marea").size)

        val albums = MusicPlayerViewModel.groupAlbums(tracks)
        assertEquals(2, albums.size)
        assertEquals(2, albums.first { it.album == "Horizonte" }.trackCount)

        val artists = MusicPlayerViewModel.groupArtists(tracks)
        assertEquals(2, artists.size)
        assertEquals(2, artists.first { it.artist == "Banda Norte" }.trackCount)

        val folders = MusicPlayerViewModel.groupFolders(tracks)
        assertEquals(2, folders.size)
        assertEquals(2, folders.first { it.folderName == "Rock" }.trackCount)
    }

    @Test
    fun repository_handlesFavoritesPlaylistsReorderAndFolderExclusion() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, BalamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = MusicRepository(db.musicDao())
            val tracks = sampleTracks()
            repo.syncScannedTracks(tracks)

            // Favorites
            repo.toggleFavorite(tracks[0].contentUri, currentlyFavorite = false)
            assertTrue(tracks[0].contentUri in repo.favoriteUris.first())
            repo.toggleFavorite(tracks[0].contentUri, currentlyFavorite = true)
            assertFalse(tracks[0].contentUri in repo.favoriteUris.first())

            // Playlists CRUD + reorder
            val plId = repo.createPlaylist("Favoritas Ruta")
            repo.addTrackToPlaylist(plId, tracks[0].contentUri)
            repo.addTrackToPlaylist(plId, tracks[1].contentUri)
            var items = repo.observePlaylistItems(plId).first()
            assertEquals(2, items.size)
            assertEquals(tracks[0].contentUri, items[0].trackUri)

            // Reorder reversed
            repo.reorderPlaylist(plId, listOf(items[1].id, items[0].id))
            items = repo.observePlaylistItems(plId).first()
            assertEquals(tracks[1].contentUri, items[0].trackUri)

            repo.renamePlaylist(plId, "Viaje Largo")
            assertEquals("Viaje Largo", repo.playlists.first().first().name)

            repo.deletePlaylist(plId)
            assertTrue(repo.playlists.first().isEmpty())
            // Source tracks untouched
            assertEquals(3, repo.allTracks.first().size)

            // Folder exclude / restore
            repo.excludeFolder("/storage/emulated/0/Music/Rock")
            assertEquals(1, repo.allTracks.first().size)
            assertEquals(1, repo.excludedFolders.first().size)
            repo.restoreFolder("/storage/emulated/0/Music/Rock")
            assertTrue(repo.excludedFolders.first().isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun databaseMigration1to2_preservesExistingProcessedWavs() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_balam.db"
        context.deleteDatabase(dbName)

        // Create schema v1 manually and insert a processed_wavs row
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `processed_wavs` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `fileName` TEXT NOT NULL,
                            `localFilePath` TEXT NOT NULL,
                            `exportUriString` TEXT,
                            `originalComparePath` TEXT,
                            `createdAt` INTEGER NOT NULL,
                            `fileSizeBytes` INTEGER NOT NULL,
                            `originalSizeBytes` INTEGER NOT NULL,
                            `sampleRate` INTEGER NOT NULL,
                            `bitDepth` INTEGER NOT NULL,
                            `channels` INTEGER NOT NULL,
                            `durationMs` INTEGER NOT NULL,
                            `operationType` TEXT NOT NULL,
                            `isEncrypted` INTEGER NOT NULL,
                            `isCompressed` INTEGER NOT NULL,
                            `hiddenFileCount` INTEGER NOT NULL,
                            `hiddenPayloadBytes` INTEGER NOT NULL,
                            `lsbDepth` INTEGER NOT NULL,
                            `sha256Signature` TEXT NOT NULL
                        )
                        """.trimIndent(),
                    )
                    val values = ContentValues().apply {
                        put("fileName", "secreto.wav")
                        put("localFilePath", "/tmp/secreto.wav")
                        put("createdAt", 99999L)
                        put("fileSizeBytes", 1200L)
                        put("originalSizeBytes", 1000L)
                        put("sampleRate", 44100)
                        put("bitDepth", 16)
                        put("channels", 2)
                        put("durationMs", 15000L)
                        put("operationType", "HIDDEN")
                        put("isEncrypted", 1)
                        put("isCompressed", 1)
                        put("hiddenFileCount", 2)
                        put("hiddenPayloadBytes", 200L)
                        put("lsbDepth", 1)
                        put("sha256Signature", "abc123")
                    }
                    db.insert("processed_wavs", SQLiteDatabase.CONFLICT_REPLACE, values)
                }

                override fun onUpgrade(
                    db: androidx.sqlite.db.SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int,
                ) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        helper.writableDatabase.close()

        val migratedDb = Room.databaseBuilder(context, BalamDatabase::class.java, dbName)
            .addMigrations(
                BalamDatabase.MIGRATION_1_2,
                BalamDatabase.MIGRATION_2_3,
                BalamDatabase.MIGRATION_3_4,
            )
            .allowMainThreadQueries()
            .build()
        try {
            val saved = migratedDb.processedWavDao().observeAll().first()
            assertEquals(1, saved.size)
            assertEquals("secreto.wav", saved.first().fileName)

            val musicRepo = MusicRepository(migratedDb.musicDao())
            musicRepo.createPlaylist("Migrated Test")
            assertEquals(1, musicRepo.playlists.first().size)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun playerThemes_supportAllSixPresetsAndCustomPrimaryColor() {
        assertEquals(6, PlayerThemePreset.entries.size)
        val lightScheme = buildPlayerColorScheme(PlayerThemePreset.BLANCO_MINIMALISTA)
        assertTrue(lightScheme.background.luminance() > 0.7f)

        val customArgb = hsvToColorArgb(190f, 0.85f, 0.9f)
        val customScheme = buildPlayerColorScheme(PlayerThemePreset.NEGRO_ELEGANTE, customArgb)
        assertEquals(colorToHex(customArgb), colorToHex(customScheme.primary.toArgb()))
        assertTrue(customScheme.background.luminance() < 0.1f)
    }

    @Test
    fun playerPreferences_persistsThemeEqVisualizerAndLastPlayback() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PlayerPreferences(context)
        prefs.setThemePreset(PlayerThemePreset.VERDE_ESMERALDA)
        prefs.setVisualizerStyle(VisualizerStyle.CIRCULAR)
        prefs.setEqualizerState(true, EqPreset.CUSTOM, listOf(300, 100, 0, 200, 400))
        prefs.setShuffleEnabled(true)
        prefs.setRepeatMode(RepeatModeOption.ALL)
        prefs.saveLastPlayback("content://test/1", 42_000L, 7L, listOf("content://test/1", "content://test/2"))

        val loaded = prefs.settings.first()
        assertNotNull(loaded)
        assertEquals(PlayerThemePreset.VERDE_ESMERALDA, loaded.themePreset)
        assertEquals(VisualizerStyle.CIRCULAR, loaded.visualizerStyle)
        assertTrue(loaded.eqEnabled)
        assertEquals(EqPreset.CUSTOM, loaded.eqPreset)
        assertEquals(listOf(300, 100, 0, 200, 400), loaded.eqCustomBandsMb)
        assertTrue(loaded.shuffleEnabled)
        assertEquals(RepeatModeOption.ALL, loaded.repeatMode)
        assertEquals("content://test/1", loaded.lastTrackUri)
        assertEquals(42_000L, loaded.lastPositionMs)
        assertEquals(7L, loaded.lastPlaylistId)
        assertEquals(2, loaded.lastQueueUris.size)
    }
}
