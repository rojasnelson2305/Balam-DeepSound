package com.example

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.down
import androidx.compose.ui.test.up
import com.example.core.stego.BalamStegoEngine
import com.example.core.stego.EntryPreviewLoader
import com.example.core.stego.HiddenFileCategory
import com.example.core.stego.InputPayloadSource
import com.example.core.stego.StegoInspection
import com.example.core.wav.WavFileEngine
import com.example.ui.BalamApp
import com.example.ui.theme.BalamDeepSoundTheme
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BalamUpdateVerificationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val composeRule = createComposeRule()

    private fun createCarrierWav(name: String, durationSeconds: Int = 2): File {
        val file = tempFolder.newFile(name)
        val sampleRate = 44100
        val channels = 2
        val bitsPerSample = 16
        val totalFrames = sampleRate * durationSeconds
        val dataSize = totalFrames.toLong() * channels * (bitsPerSample / 8)
        FileOutputStream(file).use { out ->
            out.write(WavFileEngine.buildPcmWavHeader(dataSize, sampleRate, channels, bitsPerSample))
            val buf = ByteArray(totalFrames * channels * 2)
            val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
            for (f in 0 until totalFrames) {
                val s = (sin(2.0 * Math.PI * 440.0 * f / sampleRate) * 0.5).toFloat()
                val v = (s * 32767f).toInt().toShort()
                bb.putShort(v)
                bb.putShort(v)
            }
            out.write(buf)
        }
        return file
    }

    private fun createSolidPngBytes(width: Int, height: Int, color: Int): ByteArray {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    @Test
    fun `three real images embed load thumbnails extract second only then extract all identically`() {
        val carrier = createCarrierWav("song_three_images.wav", durationSeconds = 3)
        val output = File(tempFolder.root, "song_with_3_images.wav")
        val cacheDir = tempFolder.newFolder("preview_cache")

        val img1 = createSolidPngBytes(80, 60, Color.RED)
        val img2 = createSolidPngBytes(60, 80, Color.GREEN)
        val img3 = createSolidPngBytes(72, 72, Color.BLUE)

        val sources = listOf(
            InputPayloadSource("fotos/uno.png", img1.size.toLong()) { ByteArrayInputStream(img1) },
            InputPayloadSource("fotos/dos.png", img2.size.toLong()) { ByteArrayInputStream(img2) },
            InputPayloadSource("fotos/tres.png", img3.size.toLong()) { ByteArrayInputStream(img3) },
        )

        val embed = BalamStegoEngine.embedFiles(
            carrierWav = carrier,
            outputWav = output,
            sources = sources,
            password = null,
            compressWhenBeneficial = true,
            requestedLsbDepth = null,
            cacheDir = cacheDir,
        )
        assertEquals(3, embed.fileCount)

        // Inspect container
        val inspection = BalamStegoEngine.inspectWav(output, cacheDir)
        assertTrue(inspection is StegoInspection.ReadyContainer)
        val ready = inspection as StegoInspection.ReadyContainer
        assertEquals(3, ready.entries.size)

        // 2. Verify all 3 real thumbnails load from decoded manifest bytes
        val thumb1 = EntryPreviewLoader.loadThumbnail(ready.manifestTempFile, ready.entries[0], cacheDir)
        val thumb2 = EntryPreviewLoader.loadThumbnail(ready.manifestTempFile, ready.entries[1], cacheDir)
        val thumb3 = EntryPreviewLoader.loadThumbnail(ready.manifestTempFile, ready.entries[2], cacheDir)
        assertNotNull("Thumbnail 1 must load", thumb1)
        assertNotNull("Thumbnail 2 must load", thumb2)
        assertNotNull("Thumbnail 3 must load", thumb3)
        assertEquals(Color.RED, thumb1!!.getPixel(0, 0))
        assertEquals(Color.GREEN, thumb2!!.getPixel(0, 0))
        assertEquals(Color.BLUE, thumb3!!.getPixel(0, 0))

        // Full preview loader also works
        val full2 = EntryPreviewLoader.loadFullImage(ready.manifestTempFile, ready.entries[1], cacheDir)
        assertNotNull(full2)
        assertEquals(Color.GREEN, full2!!.getPixel(0, 0))

        // 3 & 4. Extract ONLY the second image and verify SHA-256 + bytes
        val secondOut = ByteArrayOutputStream()
        val verifySecond = BalamStegoEngine.extractEntryToStream(
            ready.manifestTempFile,
            ready.entries[1],
            secondOut,
        )
        assertTrue("Second image SHA-256 must match", verifySecond.verified)
        assertArrayEquals(img2, secondOut.toByteArray())

        // 5 & 6. Extract all 3 images together and verify exact original bytes + SHA-256
        val originals = listOf(img1, img2, img3)
        ready.entries.forEachIndexed { idx, entry ->
            val out = ByteArrayOutputStream()
            val res = BalamStegoEngine.extractEntryToStream(ready.manifestTempFile, entry, out)
            assertTrue("Entry $idx SHA-256 must match", res.verified)
            assertArrayEquals("Entry $idx bytes must match identically", originals[idx], out.toByteArray())
        }

        ready.manifestTempFile.delete()
    }

    @Test
    fun `legacy encrypted wav format remains compatible`() {
        val carrier = createCarrierWav("legacy_carrier.wav", durationSeconds = 2)
        val output = File(tempFolder.root, "legacy_hidden.wav")
        val cacheDir = tempFolder.newFolder("legacy_cache")
        val payload = "Contenido compatible previo Balam DeepSound".toByteArray(Charsets.UTF_8)

        BalamStegoEngine.embedFiles(
            carrierWav = carrier,
            outputWav = output,
            sources = listOf(
                InputPayloadSource("nota.txt", payload.size.toLong()) { ByteArrayInputStream(payload) },
            ),
            password = "ClaveLegacy123!",
            compressWhenBeneficial = true,
            requestedLsbDepth = 1,
            cacheDir = cacheDir,
        )

        val inspection = BalamStegoEngine.inspectWav(output, cacheDir)
        assertTrue(inspection is StegoInspection.EncryptedContainer)
        val locked = inspection as StegoInspection.EncryptedContainer
        val unlocked = BalamStegoEngine.unlockEncryptedWav(output, locked.header, "ClaveLegacy123!", cacheDir)
        val recovered = ByteArrayOutputStream()
        val verify = BalamStegoEngine.extractEntryToStream(unlocked.manifestTempFile, unlocked.entries.first(), recovered)
        assertTrue(verify.verified)
        assertArrayEquals(payload, recovered.toByteArray())
        unlocked.manifestTempFile.delete()
    }

    @Test
    fun `file category classifier recognizes documents images videos archives and apk`() {
        assertEquals(HiddenFileCategory.IMAGE, EntryPreviewLoader.classifyExtension("jpg"))
        assertEquals(HiddenFileCategory.IMAGE, EntryPreviewLoader.classifyExtension("PNG"))
        assertEquals(HiddenFileCategory.VIDEO, EntryPreviewLoader.classifyExtension("mp4"))
        assertEquals(HiddenFileCategory.PDF, EntryPreviewLoader.classifyExtension("pdf"))
        assertEquals(HiddenFileCategory.TEXT, EntryPreviewLoader.classifyExtension("txt"))
        assertEquals(HiddenFileCategory.WORD, EntryPreviewLoader.classifyExtension("docx"))
        assertEquals(HiddenFileCategory.EXCEL, EntryPreviewLoader.classifyExtension("xlsx"))
        assertEquals(HiddenFileCategory.ARCHIVE, EntryPreviewLoader.classifyExtension("zip"))
        assertEquals(HiddenFileCategory.APK, EntryPreviewLoader.classifyExtension("apk"))
        assertEquals(HiddenFileCategory.OTHER, EntryPreviewLoader.classifyExtension("xyz"))
    }

    @Test
    fun `app opens conventional player and three second title hold opens private mode`() {
        composeRule.mainClock.autoAdvance = true
        composeRule.setContent {
            BalamDeepSoundTheme {
                BalamApp(initialPrivateMode = false, showSplashOnStart = false)
            }
        }
        composeRule.waitForIdle()

        // 8. Conventional music player is visible on cold start
        composeRule.onNodeWithTag("public_player_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("private_settings_screen").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_hide").assertDoesNotExist()

        // 9. Hold strictly on the app name for 3 seconds (advance virtual clock cleanly)
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("app_title_secret_trigger").performTouchInput {
            down(center)
        }
        composeRule.mainClock.advanceTimeBy(1500L)
        // Still locked at 1.5s!
        composeRule.onNodeWithTag("public_player_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("private_settings_screen").assertDoesNotExist()

        // Complete 3 seconds -> private mode unlocks automatically while holding!
        composeRule.mainClock.advanceTimeBy(1700L)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("private_settings_screen").performTouchInput { up() }

        // 10. Private settings opens with all 4 existing modules accessible
        composeRule.onNodeWithTag("private_settings_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("private_open_hide").assertIsDisplayed()
        composeRule.onNodeWithTag("private_open_extract").assertIsDisplayed()
        composeRule.onNodeWithTag("private_settings_screen")
            .performScrollToNode(hasTestTag("private_open_convert"))
        composeRule.onNodeWithTag("private_open_convert").assertIsDisplayed()
        composeRule.onNodeWithTag("private_settings_screen")
            .performScrollToNode(hasTestTag("private_open_files"))
        composeRule.onNodeWithTag("private_open_files").assertIsDisplayed()

        // Return to player cleanly
        composeRule.onNodeWithTag("private_settings_screen")
            .performScrollToNode(hasTestTag("private_exit_to_player_button"))
        composeRule.onNodeWithTag("private_exit_to_player_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("public_player_screen").assertIsDisplayed()
    }
}
