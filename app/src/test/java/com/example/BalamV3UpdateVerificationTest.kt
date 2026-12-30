package com.example

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.BalamDatabase
import com.example.music.data.MediaStoreScanner
import com.example.music.data.MusicRepository
import com.example.music.data.MusicTrackEntity
import com.example.music.data.PlayerSettingsData
import com.example.music.service.AudioEffectsState
import com.example.music.theme.MusicPlayerTheme
import com.example.music.theme.PlayerThemePreset
import com.example.music.ui.BalamSplashScreen
import com.example.music.ui.MusicSettingsScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BalamV3UpdateVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun officialLogoAndDrawableResourceExist() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val logoId = context.resources.getIdentifier("balam_official_logo", "drawable", context.packageName)
        assertTrue("Official BDS logo drawable must exist", logoId != 0)
        val iconId = context.resources.getIdentifier("ic_launcher", "mipmap", context.packageName)
        assertTrue("Launcher icon mipmap must exist", iconId != 0)
        val roundId = context.resources.getIdentifier("ic_launcher_round", "mipmap", context.packageName)
        assertTrue("Round launcher icon mipmap must exist", roundId != 0)
    }

    @Test
    fun splashScreenDisplaysLogoAndVisualizerBarAndWaitsForRealInit() {
        val readyState = mutableStateOf(false)
        var finished = false

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            BalamSplashScreen(
                isAppReady = readyState.value,
                onFinished = { finished = true },
            )
        }

        // Splash renders immediately with official logo + visualizer loading bar
        composeRule.onNodeWithTag("balam_splash_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("splash_logo_image").assertIsDisplayed()
        composeRule.onNodeWithTag("splash_visualizer_bar").assertIsDisplayed()

        // After 2.2s, still held because real init isn't ready yet
        composeRule.mainClock.advanceTimeBy(2200L)
        assertFalse("Splash must wait if initialization is still in progress", finished)

        // Once real initialization completes, splash finishes smoothly
        readyState.value = true
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertTrue("Splash must exit automatically after initialization completes", finished)
    }

    @Test
    fun settingsScreenDisplaysExactCreditsCardAtBottom() {
        composeRule.setContent {
            MusicPlayerTheme(preset = PlayerThemePreset.MORADO_NOCTURNO) {
                MusicSettingsScreen(
                    settings = PlayerSettingsData(),
                    effectsState = AudioEffectsState(),
                    sleepTimerRemainingMs = 0L,
                    omittedCount = 0,
                    isPlaying = false,
                    hasRecordAudioPermission = false,
                    onSelectThemePreset = {},
                    onSetCustomAccent = {},
                    onToggleVisualizer = {},
                    onRecordAudioPermissionResult = {},
                    onSelectVisualizerStyle = {},
                    onToggleEqualizer = {},
                    onSelectEqPreset = {},
                    onUpdateEqBand = { _, _ -> },
                    onStartSleepTimer = {},
                    onCancelSleepTimer = {},
                    onOpenOmitted = {},
                    onRefreshLibrary = {},
                    bottomPadding = PaddingValues(0.dp),
                )
            }
        }

        composeRule.onNodeWithTag("music_settings_screen")
            .performScrollToNode(hasTestTag("about_credits_card"))
        composeRule.onNodeWithTag("about_credits_card").assertIsDisplayed()
        composeRule.onNodeWithText("Acerca de:").assertIsDisplayed()
        composeRule.onNodeWithText("Aplicación creada por Nelson Rojas (Rojas Balam)").assertIsDisplayed()
        composeRule.onNodeWithText("2026").assertIsDisplayed()
        composeRule.onNodeWithText("Balam App Studio").assertIsDisplayed()
    }

    @Test
    fun hideAndRestoreAudioPersistsWithoutDeletingFileAndDistinguishesDuplicateNames() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "hidden_tracks_persist_test.db"
        context.deleteDatabase(dbName)

        // Create two real files with identical filename in different folders
        val folderA = tempFolder.newFolder("Grabaciones")
        val folderB = tempFolder.newFolder("Musica")
        val voiceFile = File(folderA, "nota.m4a").apply { writeBytes("voice-recording-data".toByteArray()) }
        val songFile = File(folderB, "nota.m4a").apply { writeBytes("music-track-data".toByteArray()) }

        val voiceTrack = MusicTrackEntity(
            contentUri = "content://media/external/audio/media/101",
            mediaId = 101L,
            filePath = voiceFile.absolutePath,
            fileName = "nota.m4a",
            folderPath = folderA.absolutePath,
            folderName = "Grabaciones",
            title = "nota",
            artist = "Artista desconocido",
            album = "Grabaciones",
            durationMs = 15_000L,
            dateAddedSec = 10L,
            sizeBytes = 20_000L,
            mimeType = "audio/mp4",
            format = "M4A",
            albumId = 0L,
        )
        val songTrack = MusicTrackEntity(
            contentUri = "content://media/external/audio/media/202",
            mediaId = 202L,
            filePath = songFile.absolutePath,
            fileName = "nota.m4a",
            folderPath = folderB.absolutePath,
            folderName = "Musica",
            title = "nota",
            artist = "Banda Real",
            album = "Álbum",
            durationMs = 200_000L,
            dateAddedSec = 20L,
            sizeBytes = 5_000_000L,
            mimeType = "audio/mp4",
            format = "M4A",
            albumId = 5L,
        )

        var db = Room.databaseBuilder(context, BalamDatabase::class.java, dbName)
            .addMigrations(
                BalamDatabase.MIGRATION_1_2,
                BalamDatabase.MIGRATION_2_3,
                BalamDatabase.MIGRATION_3_4,
            )
            .allowMainThreadQueries()
            .build()
        try {
            val repo = MusicRepository(db.musicDao())
            repo.syncScannedTracks(listOf(voiceTrack, songTrack))
            val plId = repo.createPlaylist("Mi Lista")
            repo.addTrackToPlaylist(plId, voiceTrack.contentUri)
            repo.addTrackToPlaylist(plId, songTrack.contentUri)

            // Hide only the voice recording
            repo.excludeTrack(voiceTrack)

            // Original file on disk must remain untouched!
            assertTrue("Original voice recording must NOT be deleted", voiceFile.exists())
            assertTrue(songFile.exists())

            // Only the music track remains in music_tracks
            val remaining = repo.allTracks.first()
            assertEquals(1, remaining.size)
            assertEquals(songTrack.contentUri, remaining.first().contentUri)

            // Playlist itself is preserved
            assertEquals(1, repo.playlists.first().size)
        } finally {
            db.close()
        }

        // Reopen database simulating full app restart
        db = Room.databaseBuilder(context, BalamDatabase::class.java, dbName)
            .addMigrations(
                BalamDatabase.MIGRATION_1_2,
                BalamDatabase.MIGRATION_2_3,
                BalamDatabase.MIGRATION_3_4,
            )
            .allowMainThreadQueries()
            .build()
        try {
            val repo = MusicRepository(db.musicDao())
            val excluded = repo.getExcludedTracksOnce()
            assertEquals(1, excluded.size)

            // Voice recording stays excluded, identical-name song is NOT excluded
            assertTrue(
                MediaStoreScanner.isTrackExcluded(
                    voiceTrack.contentUri,
                    voiceTrack.mediaId,
                    voiceTrack.filePath,
                    excluded,
                ),
            )
            assertFalse(
                MediaStoreScanner.isTrackExcluded(
                    songTrack.contentUri,
                    songTrack.mediaId,
                    songTrack.filePath,
                    excluded,
                ),
            )

            // Restore from Audios ocultos
            repo.restoreTracks(listOf(voiceTrack.contentUri))
            assertTrue(repo.getExcludedTracksOnce().isEmpty())
            assertFalse(
                MediaStoreScanner.isTrackExcluded(
                    voiceTrack.contentUri,
                    voiceTrack.mediaId,
                    voiceTrack.filePath,
                    emptyList(),
                ),
            )
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun migration2to3PreservesAllExistingMusicAndPlaylistData() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_2_to_3_test.db"
        context.deleteDatabase(dbName)

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: SupportSQLiteDatabase) {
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
                    BalamDatabase.MIGRATION_1_2.migrate(db)
                    db.insert(
                        "music_playlists",
                        SQLiteDatabase.CONFLICT_REPLACE,
                        ContentValues().apply {
                            put("name", "Favoritas v2")
                            put("createdAt", 10L)
                            put("updatedAt", 20L)
                        },
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        FrameworkSQLiteOpenHelperFactory().create(config).writableDatabase.close()

        val upgraded = Room.databaseBuilder(context, BalamDatabase::class.java, dbName)
            .addMigrations(
                BalamDatabase.MIGRATION_1_2,
                BalamDatabase.MIGRATION_2_3,
                BalamDatabase.MIGRATION_3_4,
            )
            .allowMainThreadQueries()
            .build()
        try {
            val repo = MusicRepository(upgraded.musicDao())
            assertEquals("Favoritas v2", repo.playlists.first().first().name)
            assertTrue(repo.excludedTracks.first().isEmpty())
        } finally {
            upgraded.close()
            context.deleteDatabase(dbName)
        }
    }
}
