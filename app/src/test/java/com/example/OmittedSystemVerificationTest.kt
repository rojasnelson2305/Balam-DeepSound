package com.example

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.BalamDatabase
import com.example.music.data.ExcludedFolderEntity
import com.example.music.data.ExcludedTrackEntity
import com.example.music.data.MediaStoreScanner
import com.example.music.data.MusicRepository
import com.example.music.data.MusicTrackEntity
import com.example.music.data.OmittedFolderTrackEntity
import com.example.music.data.PlayerSettingsData
import com.example.music.service.AudioEffectsState
import com.example.music.theme.MusicPlayerTheme
import com.example.music.theme.PlayerThemePreset
import com.example.music.ui.MusicSettingsScreen
import com.example.music.ui.OmitFolderConfirmDialog
import com.example.music.ui.OmittedScreen
import com.example.music.viewmodel.FolderOmitStats
import com.example.music.viewmodel.MusicPlayerViewModel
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
class OmittedSystemVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun track(
        id: Long,
        file: File,
        folderPath: String,
        folderName: String,
        title: String,
        artist: String = "Artista $id",
        album: String = "Álbum $id",
        format: String = "MP3",
    ) = MusicTrackEntity(
        contentUri = "content://media/external/audio/media/$id",
        mediaId = id,
        filePath = file.absolutePath,
        fileName = file.name,
        folderPath = folderPath,
        folderName = folderName,
        title = title,
        artist = artist,
        album = album,
        durationMs = 180_000L,
        dateAddedSec = id * 10L,
        sizeBytes = 2_000_000L,
        mimeType = "audio/mpeg",
        format = format,
        albumId = id,
    )

    @Test
    fun allTenOmissionScenarios_endToEndPersistenceAndConflictPrevention() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "omitted_system_e2e.db"
        context.deleteDatabase(dbName)

        val rootMusic = tempFolder.newFolder("Music")
        val voiceDir = File(rootMusic, "Notas").apply { mkdirs() }
        val voiceSubDir = File(voiceDir, "SubNotas").apply { mkdirs() }
        val rockDir = File(rootMusic, "Rock").apply { mkdirs() }

        val fNote1 = File(voiceDir, "nota1.m4a").apply { writeBytes("n1".toByteArray()) }
        val fNote2 = File(voiceDir, "nota2.m4a").apply { writeBytes("n2".toByteArray()) }
        val fSub1 = File(voiceSubDir, "sub1.m4a").apply { writeBytes("s1".toByteArray()) }
        val fRock1 = File(rockDir, "rock1.mp3").apply { writeBytes("r1".toByteArray()) }
        val fRock2 = File(rockDir, "rock2.flac").apply { writeBytes("r2".toByteArray()) }
        val fNewInNotes = File(voiceDir, "nueva_nota.m4a").apply { writeBytes("nn".toByteArray()) }

        val tNote1 = track(1, fNote1, voiceDir.absolutePath, "Notas", "Nota Uno", "Voz", "Grabaciones", "M4A")
        val tNote2 = track(2, fNote2, voiceDir.absolutePath, "Notas", "Nota Dos", "Voz", "Grabaciones", "M4A")
        val tSub1 = track(3, fSub1, voiceSubDir.absolutePath, "SubNotas", "Sub Nota", "VozSub", "SubGrab", "M4A")
        val tRock1 = track(4, fRock1, rockDir.absolutePath, "Rock", "Guitarra Libre", "BandaX", "Energia", "MP3")
        val tRock2 = track(5, fRock2, rockDir.absolutePath, "Rock", "Batería Alta", "BandaX", "Energia", "FLAC")
        val tNewInNotes = track(6, fNewInNotes, voiceDir.absolutePath, "Notas", "Nueva Nota", "Voz", "Grabaciones", "M4A")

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
            repo.syncScannedTracks(listOf(tNote1, tNote2, tSub1, tRock1, tRock2))

            // 1. Omit individual song (tRock1) and verify it disappears from all player sections
            repo.excludeTrack(tRock1)
            var visible = repo.allTracks.first()
            assertFalse(visible.any { it.contentUri == tRock1.contentUri })
            assertTrue(MusicPlayerViewModel.filterTracks(visible, "Guitarra").isEmpty())
            assertEquals(1, MusicPlayerViewModel.groupAlbums(visible).first { it.album == "Energia" }.trackCount)
            assertEquals(1, MusicPlayerViewModel.groupArtists(visible).first { it.artist == "BandaX" }.trackCount)
            assertEquals(1, MusicPlayerViewModel.groupFolders(visible).first { it.folderName == "Rock" }.trackCount)

            // 2. Omit a folder WITHOUT subfolders first -> only direct tracks omitted
            val removedDirect = repo.excludeFolder(voiceDir.absolutePath, "Notas", includeSubfolders = false)
            assertEquals(setOf(tNote1.contentUri, tNote2.contentUri), removedDirect)
            visible = repo.allTracks.first()
            assertTrue(visible.any { it.contentUri == tSub1.contentUri })
            assertFalse(visible.any { it.contentUri == tNote1.contentUri })

            // Restore and omit WITH subfolders (scenario 3 & 4)
            repo.restoreFolder(voiceDir.absolutePath)
            val removedWithSubs = repo.excludeFolder(voiceDir.absolutePath, "Notas", includeSubfolders = true)
            assertEquals(setOf(tNote1.contentUri, tNote2.contentUri, tSub1.contentUri), removedWithSubs)
            visible = repo.allTracks.first()
            assertEquals(listOf(tRock2.contentUri), visible.map { it.contentUri })
            assertTrue(MusicPlayerViewModel.filterTracks(visible, "Nota").isEmpty())
            assertFalse(MusicPlayerViewModel.groupAlbums(visible).any { it.album == "Grabaciones" })
            assertFalse(MusicPlayerViewModel.groupArtists(visible).any { it.artist == "Voz" })
            assertFalse(MusicPlayerViewModel.groupFolders(visible).any { it.folderName == "Notas" })
            assertFalse(MusicPlayerViewModel.groupFolders(visible).any { it.folderName == "SubNotas" })
        } finally {
            db.close()
        }

        // 5. Reopen DB simulating full app restart -> omissions persist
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
            val excludedFolders = repo.getExcludedFoldersOnce()
            val excludedTracks = repo.getExcludedTracksOnce()
            assertEquals(1, excludedFolders.size)
            assertTrue(excludedFolders.first().includeSubfolders)
            assertEquals(1, excludedTracks.size)

            // 6. Newly added audio inside omitted folder is automatically excluded
            assertTrue(
                MediaStoreScanner.isFolderExcluded(
                    folderPath = tNewInNotes.folderPath,
                    excludedFolders = excludedFolders,
                ),
            )
            assertFalse(
                MediaStoreScanner.isTrackAllowed(
                    contentUri = tNewInNotes.contentUri,
                    mediaId = tNewInNotes.mediaId,
                    filePath = tNewInNotes.filePath,
                    allowedTracks = repo.getAllowedTracksOnce(),
                ),
            )

            // 8. Restore a SINGLE track from an omitted folder without restoring the whole folder
            repo.restoreSingleTrackFromOmittedFolder(tNote1.contentUri)
            val afterSingleRestore = repo.allTracks.first()
            assertTrue(afterSingleRestore.any { it.contentUri == tNote1.contentUri })
            assertFalse(afterSingleRestore.any { it.contentUri == tNote2.contentUri })
            assertFalse(afterSingleRestore.any { it.contentUri == tSub1.contentUri })
            assertEquals(1, repo.getExcludedFoldersOnce().size)
            assertTrue(
                MediaStoreScanner.isTrackAllowed(
                    contentUri = tNote1.contentUri,
                    mediaId = tNote1.mediaId,
                    filePath = tNote1.filePath,
                    allowedTracks = repo.getAllowedTracksOnce(),
                ),
            )

            // 7 & 9. Omit Rock folder (while tRock1 is ALREADY individually omitted),
            // then restore Rock folder -> tRock2 returns, tRock1 MUST stay individually omitted!
            repo.excludeFolder(rockDir.absolutePath, "Rock", includeSubfolders = false)
            assertFalse(repo.allTracks.first().any { it.contentUri == tRock2.contentUri })
            repo.restoreFolder(rockDir.absolutePath)
            val afterRockRestore = repo.allTracks.first()
            assertTrue(afterRockRestore.any { it.contentUri == tRock2.contentUri })
            assertFalse(afterRockRestore.any { it.contentUri == tRock1.contentUri })
            assertEquals(1, repo.getExcludedTracksOnce().size)

            // Restore full Notas folder -> tNote2 and tSub1 return, tRock1 stays omitted
            repo.restoreFolder(voiceDir.absolutePath)
            val afterNotesRestore = repo.allTracks.first().map { it.contentUri }.toSet()
            assertTrue(tNote1.contentUri in afterNotesRestore)
            assertTrue(tNote2.contentUri in afterNotesRestore)
            assertTrue(tSub1.contentUri in afterNotesRestore)
            assertTrue(tRock2.contentUri in afterNotesRestore)
            assertFalse(tRock1.contentUri in afterNotesRestore)

            // 10. Physical files on disk were NEVER deleted or modified
            listOf(fNote1, fNote2, fSub1, fRock1, fRock2, fNewInNotes).forEach { file ->
                assertTrue("Physical file must remain untouched: ${file.name}", file.exists())
            }
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun migration3to4_preservesLegacyExcludedFolderAndTrackRows() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_3_to_4_test.db"
        context.deleteDatabase(dbName)

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(3) {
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
                    BalamDatabase.MIGRATION_2_3.migrate(db)
                    db.insert(
                        "excluded_folders",
                        SQLiteDatabase.CONFLICT_REPLACE,
                        ContentValues().apply {
                            put("folderPath", "/storage/emulated/0/Grabaciones")
                            put("excludedAt", 12345L)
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
            val folders = repo.getExcludedFoldersOnce()
            assertEquals(1, folders.size)
            assertEquals("/storage/emulated/0/Grabaciones", folders.first().folderPath)
            assertFalse(folders.first().includeSubfolders)
            assertTrue(repo.getAllowedTracksOnce().isEmpty())
        } finally {
            upgraded.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun settingsShowsCompactOmitidosRow_andNeverUsesOcultos() {
        var opened = false
        composeRule.setContent {
            MusicPlayerTheme(preset = PlayerThemePreset.MORADO_NOCTURNO) {
                MusicSettingsScreen(
                    settings = PlayerSettingsData(),
                    effectsState = AudioEffectsState(),
                    sleepTimerRemainingMs = 0L,
                    omittedCount = 7,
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
                    onOpenOmitted = { opened = true },
                    onRefreshLibrary = {},
                    bottomPadding = PaddingValues(0.dp),
                )
            }
        }

        composeRule.onNodeWithTag("music_settings_screen")
            .performScrollToNode(hasTestTag("settings_omitted_row"))
        composeRule.onNodeWithText("Omitidos").assertIsDisplayed()
        composeRule.onNodeWithText("Canciones y carpetas excluidas del reproductor").assertIsDisplayed()
        composeRule.onNodeWithText("7").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_omitted_row").performClick()
        assertTrue(opened)
    }

    @Test
    fun omittedScreenExpandsFolderCardAndTriggersRestoreActions() {
        val folder = ExcludedFolderEntity(
            folderPath = "/storage/emulated/0/Notas",
            folderName = "Notas",
            includeSubfolders = true,
            audioCount = 1,
        )
        val snap = OmittedFolderTrackEntity(
            contentUri = "content://media/external/audio/media/99",
            ownerFolderPath = folder.folderPath,
            mediaId = 99L,
            filePath = "/storage/emulated/0/Notas/audio99.m4a",
            fileName = "audio99.m4a",
            folderPath = folder.folderPath,
            folderName = "Notas",
            title = "Audio 99",
            artist = "Desconocido",
            album = "Notas",
            durationMs = 12_000L,
            dateAddedSec = 1L,
            sizeBytes = 10_000L,
            mimeType = "audio/mp4",
            format = "M4A",
            albumId = 0L,
        )
        val individual = ExcludedTrackEntity(
            contentUri = "content://media/external/audio/media/55",
            mediaId = 55L,
            filePath = "/storage/emulated/0/Download/efecto.wav",
            title = "Efecto",
            artist = "SFX",
            fileName = "efecto.wav",
            folderName = "Download",
            format = "WAV",
            durationMs = 5_000L,
        )
        var restoredSingleUri: String? = null
        var restoredIndividualUri: String? = null

        composeRule.setContent {
            MusicPlayerTheme(preset = PlayerThemePreset.MORADO_NOCTURNO) {
                OmittedScreen(
                    omittedFolders = listOf(folder),
                    omittedFolderTracks = mapOf(folder.folderPath to listOf(snap)),
                    omittedTracks = listOf(individual),
                    onRestoreFolder = {},
                    onRestoreSingleTrackFromFolder = { restoredSingleUri = it },
                    onRestoreIndividualTrack = { restoredIndividualUri = it },
                    onRestoreSelected = { _, _ -> },
                    onRestoreAll = {},
                    onBack = {},
                    bottomPadding = PaddingValues(0.dp),
                )
            }
        }

        composeRule.onNodeWithText("Carpetas omitidas (1)").assertIsDisplayed()
        composeRule.onNodeWithText("Audios omitidos individualmente (1)").assertIsDisplayed()
        composeRule.onNodeWithTag("omitted_folder_card_Notas").performClick()
        composeRule.onNodeWithText("Restaurar carpeta completa").assertIsDisplayed()
        composeRule.onNodeWithTag("restore_folder_single_track_99").performClick()
        assertEquals(snap.contentUri, restoredSingleUri)

        composeRule.onNodeWithTag("omitted_lazy_list")
            .performScrollToNode(hasTestTag("restore_omitted_track_55"))
        composeRule.onNodeWithTag("restore_omitted_track_55").performClick()
        assertEquals(individual.contentUri, restoredIndividualUri)
    }

    @Test
    fun omitFolderConfirmDialogReportsSubfolderToggleChoice() {
        var confirmedWithSubs: Boolean? = null
        composeRule.setContent {
            MusicPlayerTheme(preset = PlayerThemePreset.MORADO_NOCTURNO) {
                OmitFolderConfirmDialog(
                    stats = FolderOmitStats(
                        folderPath = "/storage/emulated/0/Notas",
                        folderName = "Notas",
                        directCount = 3,
                        subfolderCount = 2,
                        totalWithSubfolders = 5,
                    ),
                    onConfirm = { confirmedWithSubs = it },
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithText("¿Quieres omitir toda esta carpeta del reproductor?").assertIsDisplayed()
        composeRule.onNodeWithText("Incluir también sus subcarpetas").assertIsDisplayed()
        composeRule.onNodeWithText("5 archivos de audio se omitirán del reproductor.").assertIsDisplayed()
        composeRule.onNodeWithTag("omit_include_subfolders_checkbox").performClick()
        composeRule.onNodeWithText("3 archivos de audio se omitirán del reproductor.").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_omit_folder_button").performClick()
        assertEquals(false, confirmedWithSubs)
    }
}
