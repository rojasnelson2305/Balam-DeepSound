package com.example

import com.example.core.crypto.BalamCrypto
import com.example.core.crypto.WrongPasswordOrCorruptedException
import com.example.core.stego.BalamStegoEngine
import com.example.core.stego.InputPayloadSource
import com.example.core.stego.StegoInspection
import com.example.core.wav.InvalidWavException
import com.example.core.wav.WavFileEngine
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin
import kotlin.random.Random

class BalamStegoRoundTripTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createSyntheticPcmWav(
        fileName: String,
        sampleRate: Int = 44100,
        channels: Int = 2,
        bitsPerSample: Int = 16,
        durationSeconds: Int = 2,
    ): File {
        val file = tempFolder.newFile(fileName)
        val totalFrames = sampleRate * durationSeconds
        val bytesPerSample = bitsPerSample / 8
        val dataSize = totalFrames.toLong() * channels * bytesPerSample
        val header = WavFileEngine.buildPcmWavHeader(dataSize, sampleRate, channels, bitsPerSample)

        FileOutputStream(file).use { out ->
            out.write(header)
            val pcmBuf = ByteArray(totalFrames * channels * bytesPerSample)
            val bb = ByteBuffer.wrap(pcmBuf).order(ByteOrder.LITTLE_ENDIAN)
            for (frame in 0 until totalFrames) {
                val sampleFloat = (sin(2.0 * Math.PI * 440.0 * frame / sampleRate) * 0.6).toFloat()
                for (ch in 0 until channels) {
                    if (bitsPerSample == 16) {
                        bb.putShort((sampleFloat * 32767f).toInt().toShort())
                    } else if (bitsPerSample == 24) {
                        val v = (sampleFloat * 8_388_607f).toInt()
                        bb.put((v and 0xFF).toByte())
                        bb.put(((v ushr 8) and 0xFF).toByte())
                        bb.put(((v ushr 16) and 0xFF).toByte())
                    }
                }
            }
            out.write(pcmBuf)
            out.flush()
        }
        return file
    }

    @Test
    fun `round trip multiple files and folder structure with 16bit WAV and AES-256-GCM`() {
        val carrier = createSyntheticPcmWav("carrier_16.wav", 44100, 2, 16, 2)
        val output = File(tempFolder.root, "hidden_16.wav")
        val cacheDir = tempFolder.newFolder("cache1")

        val docBytes = "Documento secreto de Balam DeepSound con acentos: áéíóú ñ".repeat(20).toByteArray(Charsets.UTF_8)
        val binaryBytes = Random(42).nextBytes(4096)

        val sources = listOf(
            InputPayloadSource("docs/secreto.txt", docBytes.size.toLong()) { ByteArrayInputStream(docBytes) },
            InputPayloadSource("backup/subcarpeta/datos.bin", binaryBytes.size.toLong()) { ByteArrayInputStream(binaryBytes) },
        )

        val embedResult = BalamStegoEngine.embedFiles(
            carrierWav = carrier,
            outputWav = output,
            sources = sources,
            password = "Balam#Password2026",
            compressWhenBeneficial = true,
            requestedLsbDepth = null, // Auto
            cacheDir = cacheDir,
        )

        assertEquals(2, embedResult.fileCount)
        assertTrue(embedResult.isEncrypted)
        assertTrue(embedResult.wasCompressed)
        // Output WAV size must remain identical to carrier WAV size!
        assertEquals(carrier.length(), output.length())

        // Detect container automatically
        val inspection = BalamStegoEngine.inspectWav(output, cacheDir)
        assertTrue("Expected EncryptedContainer", inspection is StegoInspection.EncryptedContainer)
        val locked = inspection as StegoInspection.EncryptedContainer

        // Wrong password MUST fail
        var wrongRejected = false
        try {
            BalamStegoEngine.unlockEncryptedWav(output, locked.header, "ClaveIncorrecta", cacheDir)
        } catch (_: WrongPasswordOrCorruptedException) {
            wrongRejected = true
        }
        assertTrue("Expected wrong password to throw WrongPasswordOrCorruptedException", wrongRejected)

        // Correct password recovers both files identically with verified SHA-256
        val unlocked = BalamStegoEngine.unlockEncryptedWav(output, locked.header, "Balam#Password2026", cacheDir)
        assertEquals(2, unlocked.entries.size)
        assertEquals("docs/secreto.txt", unlocked.entries[0].relativePath)
        assertEquals("backup/subcarpeta/datos.bin", unlocked.entries[1].relativePath)

        val out1 = ByteArrayOutputStream()
        val verify1 = BalamStegoEngine.extractEntryToStream(unlocked.manifestTempFile, unlocked.entries[0], out1)
        assertTrue(verify1.verified)
        assertArrayEquals(docBytes, out1.toByteArray())

        val out2 = ByteArrayOutputStream()
        val verify2 = BalamStegoEngine.extractEntryToStream(unlocked.manifestTempFile, unlocked.entries[1], out2)
        assertTrue(verify2.verified)
        assertArrayEquals(binaryBytes, out2.toByteArray())

        unlocked.manifestTempFile.delete()
    }

    @Test
    fun `round trip 24bit WAV across LSB depths 1 2 3 and 4 without password`() {
        val carrier = createSyntheticPcmWav("carrier_24.wav", 48000, 1, 24, 1)
        val cacheDir = tempFolder.newFolder("cache2")
        val payload = Random(123).nextBytes(2503) // odd size to test cross-sample packing

        for (depth in 1..4) {
            val output = File(tempFolder.root, "hidden_lsb_$depth.wav")
            val embed = BalamStegoEngine.embedFiles(
                carrierWav = carrier,
                outputWav = output,
                sources = listOf(
                    InputPayloadSource("prueba_$depth.bin", payload.size.toLong()) { ByteArrayInputStream(payload) },
                ),
                password = null,
                compressWhenBeneficial = false,
                requestedLsbDepth = depth,
                cacheDir = cacheDir,
            )
            assertEquals(depth, embed.lsbDepthUsed)
            assertFalse(embed.isEncrypted)

            val inspection = BalamStegoEngine.inspectWav(output, cacheDir)
            assertTrue("Depth $depth should be ReadyContainer", inspection is StegoInspection.ReadyContainer)
            val ready = inspection as StegoInspection.ReadyContainer
            val recovered = ByteArrayOutputStream()
            val integrity = BalamStegoEngine.extractEntryToStream(ready.manifestTempFile, ready.entries.first(), recovered)
            assertTrue("SHA-256 must match at $depth LSB", integrity.verified)
            assertArrayEquals("Bytes must match identically at $depth LSB", payload, recovered.toByteArray())
            ready.manifestTempFile.delete()
        }
    }

    @Test
    fun `clean WAV reports NoContainer and corrupted WAV throws InvalidWavException`() {
        val clean = createSyntheticPcmWav("clean.wav", 44100, 2, 16, 1)
        val cacheDir = tempFolder.newFolder("cache3")
        val insp = BalamStegoEngine.inspectWav(clean, cacheDir)
        assertTrue(insp is StegoInspection.NoContainer)

        val broken = tempFolder.newFile("broken.wav")
        broken.writeBytes("NOT_A_WAV_FILE".toByteArray())
        var threw = false
        try {
            WavFileEngine.parse(broken)
        } catch (_: InvalidWavException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun `PBKDF2 key derivation produces deterministic key for same salt and password`() {
        val params = BalamCrypto.generateParams(iterations = 10_000)
        val k1 = BalamCrypto.deriveKeyBytes("secret".toCharArray(), params.salt, params.iterations)
        val k2 = BalamCrypto.deriveKeyBytes("secret".toCharArray(), params.salt, params.iterations)
        assertEquals(32, k1.size)
        assertArrayEquals(k1, k2)
    }
}
