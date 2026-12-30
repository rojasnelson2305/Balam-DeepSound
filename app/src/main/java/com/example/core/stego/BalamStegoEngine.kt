package com.example.core.stego

import com.example.core.crypto.BalamCrypto
import com.example.core.crypto.CryptoParams
import com.example.core.crypto.WrongPasswordOrCorruptedException
import com.example.core.util.FormatUtils
import com.example.core.util.FormatUtils.toHexString
import com.example.core.wav.WavFileEngine
import com.example.core.wav.WavInfo
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

class StegoException(message: String, cause: Throwable? = null) : IOException(message, cause)

data class InputPayloadSource(
    val relativePath: String,
    val sizeBytes: Long,
    val openStream: () -> InputStream,
)

data class BldsHeader(
    val version: Int,
    val flags: Int,
    val lsbDepth: Int,
    val payloadLength: Long,
    val kdfIterations: Int,
    val salt: ByteArray,
    val iv: ByteArray,
) {
    val isEncrypted: Boolean get() = (flags and FLAG_ENCRYPTED) != 0
    val isCompressed: Boolean get() = (flags and FLAG_COMPRESSED) != 0

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BldsHeader) return false
        return version == other.version &&
            flags == other.flags &&
            lsbDepth == other.lsbDepth &&
            payloadLength == other.payloadLength &&
            kdfIterations == other.kdfIterations &&
            salt.contentEquals(other.salt) &&
            iv.contentEquals(other.iv)
    }

    override fun hashCode(): Int {
        var result = version
        result = 31 * result + flags
        result = 31 * result + lsbDepth
        result = 31 * result + payloadLength.hashCode()
        result = 31 * result + kdfIterations
        result = 31 * result + salt.contentHashCode()
        result = 31 * result + iv.contentHashCode()
        return result
    }

    companion object {
        const val MAGIC = "BLDS"
        const val VERSION = 1
        const val HEADER_BYTES = 64
        const val HEADER_SAMPLES = 512L // 64 bytes * 8 bits at 1 LSB/sample
        const val FLAG_ENCRYPTED = 0x01
        const val FLAG_COMPRESSED = 0x02

        fun serialize(header: BldsHeader): ByteArray {
            val buf = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.BIG_ENDIAN)
            buf.put(MAGIC.toByteArray(Charsets.US_ASCII))
            buf.put(header.version.toByte())
            buf.put(header.flags.toByte())
            buf.put(header.lsbDepth.toByte())
            buf.put(0.toByte()) // reserved
            buf.putLong(header.payloadLength)
            buf.putInt(header.kdfIterations)
            buf.put(header.salt.copyOf(BalamCrypto.SALT_SIZE_BYTES))
            buf.put(header.iv.copyOf(BalamCrypto.IV_SIZE_BYTES))
            val body = buf.array().copyOfRange(0, 48)
            val hashPrefix = BalamCrypto.sha256(body).copyOfRange(0, 16)
            buf.put(hashPrefix)
            return buf.array()
        }

        fun tryParse(raw: ByteArray): BldsHeader? {
            if (raw.size != HEADER_BYTES) return null
            val magic = String(raw, 0, 4, Charsets.US_ASCII)
            if (magic != MAGIC) return null

            val body = raw.copyOfRange(0, 48)
            val expectedPrefix = BalamCrypto.sha256(body).copyOfRange(0, 16)
            val actualPrefix = raw.copyOfRange(48, 64)
            if (!expectedPrefix.contentEquals(actualPrefix)) return null

            val buf = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN)
            buf.position(4)
            val version = buf.get().toInt() and 0xFF
            if (version != VERSION) return null
            val flags = buf.get().toInt() and 0xFF
            val lsbDepth = buf.get().toInt() and 0xFF
            if (lsbDepth !in 1..4) return null
            buf.get() // reserved
            val payloadLength = buf.long
            if (payloadLength <= 0L) return null
            val kdfIterations = buf.int
            val salt = ByteArray(BalamCrypto.SALT_SIZE_BYTES).also { buf.get(it) }
            val iv = ByteArray(BalamCrypto.IV_SIZE_BYTES).also { buf.get(it) }

            return BldsHeader(
                version = version,
                flags = flags,
                lsbDepth = lsbDepth,
                payloadLength = payloadLength,
                kdfIterations = kdfIterations,
                salt = salt,
                iv = iv,
            )
        }
    }
}

data class HiddenFileEntry(
    val index: Int,
    val relativePath: String,
    val sizeBytes: Long,
    val sha256Hex: String,
    val dataOffsetInManifest: Long,
) {
    val displayName: String
        get() = relativePath.substringAfterLast('/')
    val folderPath: String
        get() = if ('/' in relativePath) relativePath.substringBeforeLast('/') else ""
    val extension: String
        get() = FormatUtils.extractExtension(displayName)
}

data class EmbedResult(
    val outputFile: File,
    val wavInfo: WavInfo,
    val fileCount: Int,
    val rawPayloadBytes: Long,
    val finalEmbeddedBytes: Long,
    val lsbDepthUsed: Int,
    val wasCompressed: Boolean,
    val isEncrypted: Boolean,
    val outputSha256Hex: String,
)

data class ExtractionIntegrityResult(
    val entry: HiddenFileEntry,
    val actualSha256Hex: String,
    val verified: Boolean,
)

sealed interface StegoInspection {
    data class NoContainer(val wavInfo: WavInfo) : StegoInspection
    data class EncryptedContainer(
        val wavInfo: WavInfo,
        val header: BldsHeader,
    ) : StegoInspection
    data class ReadyContainer(
        val wavInfo: WavInfo,
        val header: BldsHeader,
        val entries: List<HiddenFileEntry>,
        val manifestTempFile: File,
    ) : StegoInspection
}

object BalamStegoEngine {
    private const val MANIFEST_MAGIC = "BMAN"
    private const val IO_BUFFER_BYTES = 64 * 1024

    /**
     * Picks the lowest LSB depth (1..4) that fits the given payload bytes,
     * preserving the highest possible audio fidelity.
     */
    fun chooseOptimalLsbDepth(wavInfo: WavInfo, payloadBytes: Long): Int? {
        for (depth in 1..4) {
            if (wavInfo.capacityBytes(depth) >= payloadBytes) return depth
        }
        return null
    }

    /**
     * Embeds one or more files (preserving names, extensions, and relative folder paths)
     * into a carrier PCM WAV file using streaming LSB steganography.
     * Optionally compresses (Deflate) and encrypts (AES-256-GCM + PBKDF2-HMAC-SHA256)
     * before embedding.
     */
    fun embedFiles(
        carrierWav: File,
        outputWav: File,
        sources: List<InputPayloadSource>,
        password: String?,
        compressWhenBeneficial: Boolean,
        requestedLsbDepth: Int?, // null = Auto
        cacheDir: File,
        isCancelled: () -> Boolean = { false },
        onProgress: (stage: String, progress: Float) -> Unit = { _, _ -> },
    ): EmbedResult {
        if (sources.isEmpty()) {
            throw StegoException("Debes seleccionar al menos un archivo para ocultar.")
        }
        val wavInfo = WavFileEngine.parse(carrierWav)

        val rawManifestFile = File.createTempFile("balam_raw_", ".bin", cacheDir)
        val compressedFile = File.createTempFile("balam_cmp_", ".bin", cacheDir)
        val encryptedFile = File.createTempFile("balam_enc_", ".bin", cacheDir)

        try {
            // 1. Build streaming BMAN manifest with SHA-256 integrity hash per file
            onProgress("Empaquetando archivos y calculando SHA-256…", 0.05f)
            val totalInputBytes = sources.sumOf { it.sizeBytes.coerceAtLeast(0L) }.coerceAtLeast(1L)
            var packedBytes = 0L
            DataOutputStream(BufferedOutputStream(FileOutputStream(rawManifestFile), IO_BUFFER_BYTES)).use { dos ->
                dos.write(MANIFEST_MAGIC.toByteArray(Charsets.US_ASCII))
                dos.writeInt(sources.size)

                for (source in sources) {
                    if (isCancelled()) throw StegoException("Operación cancelada por el usuario.")
                    val safePath = FormatUtils.sanitizeRelativePath(source.relativePath)
                    val pathBytes = safePath.toByteArray(Charsets.UTF_8)

                    // Stage single entry to temp file to know exact size & SHA-256 even for dynamic SAF streams
                    val entryTemp = File.createTempFile("balam_entry_", ".bin", cacheDir)
                    try {
                        val digest = MessageDigest.getInstance("SHA-256")
                        var entryLen = 0L
                        val buf = ByteArray(IO_BUFFER_BYTES)
                        source.openStream().use { input ->
                            BufferedOutputStream(FileOutputStream(entryTemp), IO_BUFFER_BYTES).use { out ->
                                while (true) {
                                    if (isCancelled()) throw StegoException("Operación cancelada por el usuario.")
                                    val r = input.read(buf)
                                    if (r <= 0) break
                                    out.write(buf, 0, r)
                                    digest.update(buf, 0, r)
                                    entryLen += r
                                    packedBytes += r
                                    val frac = (packedBytes.toFloat() / totalInputBytes.toFloat()).coerceIn(0f, 1f)
                                    onProgress("Empaquetando archivos…", 0.05f + frac * 0.25f)
                                }
                                out.flush()
                            }
                        }

                        val entryHash = digest.digest()
                        dos.writeInt(pathBytes.size)
                        dos.write(pathBytes)
                        dos.writeLong(entryLen)
                        dos.write(entryHash)
                        FileInputStream(entryTemp).use { entryIn ->
                            entryIn.copyTo(dos, IO_BUFFER_BYTES)
                        }
                    } finally {
                        entryTemp.delete()
                    }
                }
                dos.flush()
            }

            val rawManifestBytes = rawManifestFile.length()

            // 2. Optional Deflate compression (keep only when smaller)
            var flags = 0
            var stageFile = rawManifestFile
            var wasCompressed = false
            if (compressWhenBeneficial) {
                onProgress("Comprimiendo contenedor…", 0.34f)
                FileInputStream(rawManifestFile).use { input ->
                    DeflaterOutputStream(
                        BufferedOutputStream(FileOutputStream(compressedFile), IO_BUFFER_BYTES),
                        Deflater(Deflater.DEFAULT_COMPRESSION),
                    ).use { defOut ->
                        val buf = ByteArray(IO_BUFFER_BYTES)
                        while (true) {
                            if (isCancelled()) throw StegoException("Operación cancelada por el usuario.")
                            val r = input.read(buf)
                            if (r <= 0) break
                            defOut.write(buf, 0, r)
                        }
                        defOut.finish()
                    }
                }
                if (compressedFile.length() < rawManifestFile.length()) {
                    stageFile = compressedFile
                    flags = flags or BldsHeader.FLAG_COMPRESSED
                    wasCompressed = true
                }
            }

            // 3. Optional AES-256-GCM encryption BEFORE embedding
            val hasPassword = !password.isNullOrEmpty()
            var salt = ByteArray(BalamCrypto.SALT_SIZE_BYTES)
            var iv = ByteArray(BalamCrypto.IV_SIZE_BYTES)
            var iterations = 0
            if (hasPassword) {
                onProgress("Cifrando con AES-256-GCM…", 0.42f)
                val params = BalamCrypto.generateParams()
                val pwChars = password!!.toCharArray()
                try {
                    BalamCrypto.encryptFileToFile(
                        inputFile = stageFile,
                        outputFile = encryptedFile,
                        password = pwChars,
                        params = params,
                    ) { frac ->
                        if (isCancelled()) throw StegoException("Operación cancelada por el usuario.")
                        onProgress("Cifrando con AES-256-GCM…", 0.42f + frac * 0.16f)
                    }
                } finally {
                    pwChars.fill('\u0000')
                }
                stageFile = encryptedFile
                salt = params.salt
                iv = params.iv
                iterations = params.iterations
                flags = flags or BldsHeader.FLAG_ENCRYPTED
            }

            val finalPayloadBytes = stageFile.length()
            val lsbDepth = when {
                requestedLsbDepth != null && requestedLsbDepth in 1..4 -> {
                    val cap = wavInfo.capacityBytes(requestedLsbDepth)
                    if (finalPayloadBytes > cap) {
                        throw StegoException(
                            "El audio WAV no tiene espacio suficiente con $requestedLsbDepth LSB " +
                                "(necesita ${FormatUtils.formatBytes(finalPayloadBytes)}, " +
                                "disponible ${FormatUtils.formatBytes(cap)}).",
                        )
                    }
                    requestedLsbDepth
                }
                else -> chooseOptimalLsbDepth(wavInfo, finalPayloadBytes)
                    ?: throw StegoException(
                        "El audio WAV es demasiado corto para ocultar ${FormatUtils.formatBytes(finalPayloadBytes)}. " +
                            "Capac. máx. (4 LSB): ${FormatUtils.formatBytes(wavInfo.capacityBytes(4))}.",
                    )
            }

            val header = BldsHeader(
                version = BldsHeader.VERSION,
                flags = flags,
                lsbDepth = lsbDepth,
                payloadLength = finalPayloadBytes,
                kdfIterations = iterations,
                salt = salt,
                iv = iv,
            )
            val headerBytes = BldsHeader.serialize(header)

            // 4. Stream-embed header (1 LSB) + payload (lsbDepth LSB) into carrier WAV
            onProgress("Inyectando bits en el audio PCM…", 0.60f)
            embedStreamIntoWav(
                carrierWav = carrierWav,
                wavInfo = wavInfo,
                outputWav = outputWav,
                headerBytes = headerBytes,
                payloadFile = stageFile,
                lsbDepth = lsbDepth,
                isCancelled = isCancelled,
                onProgress = { frac ->
                    onProgress("Inyectando bits (${lsbDepth} LSB)…", 0.60f + frac * 0.36f)
                },
            )

            onProgress("Calculando firma SHA-256 final…", 0.97f)
            val outHash = BalamCrypto.sha256FileHex(outputWav)
            onProgress("Completado", 1f)

            return EmbedResult(
                outputFile = outputWav,
                wavInfo = WavFileEngine.parse(outputWav),
                fileCount = sources.size,
                rawPayloadBytes = rawManifestBytes,
                finalEmbeddedBytes = finalPayloadBytes,
                lsbDepthUsed = lsbDepth,
                wasCompressed = wasCompressed,
                isEncrypted = hasPassword,
                outputSha256Hex = outHash,
            )
        } catch (t: Throwable) {
            outputWav.delete()
            throw t
        } finally {
            rawManifestFile.delete()
            compressedFile.delete()
            encryptedFile.delete()
        }
    }

    /**
     * Automatically detects whether a WAV file contains a compatible Balam DeepSound container.
     * If unencrypted, parses the file manifest immediately into a temporary file.
     * If encrypted, returns [StegoInspection.EncryptedContainer] so the UI can ask for the password.
     */
    fun inspectWav(
        wavFile: File,
        cacheDir: File,
        onProgress: (stage: String, progress: Float) -> Unit = { _, _ -> },
    ): StegoInspection {
        val wavInfo = WavFileEngine.parse(wavFile)
        if (wavInfo.totalSamples < BldsHeader.HEADER_SAMPLES) {
            return StegoInspection.NoContainer(wavInfo)
        }
        val rawHeader = readHeaderBytes(wavFile, wavInfo)
        val header = BldsHeader.tryParse(rawHeader) ?: return StegoInspection.NoContainer(wavInfo)

        // Check payload bounds against carrier capacity
        val maxCap = wavInfo.capacityBytes(header.lsbDepth)
        if (header.payloadLength > maxCap) {
            throw StegoException("El contenedor oculto está truncado o el archivo WAV fue recortado.")
        }

        return if (header.isEncrypted) {
            StegoInspection.EncryptedContainer(wavInfo = wavInfo, header = header)
        } else {
            val manifestTemp = extractAndDecodePayload(
                wavFile = wavFile,
                wavInfo = wavInfo,
                header = header,
                password = null,
                cacheDir = cacheDir,
                onProgress = onProgress,
            )
            val entries = parseManifest(manifestTemp)
            StegoInspection.ReadyContainer(
                wavInfo = wavInfo,
                header = header,
                entries = entries,
                manifestTempFile = manifestTemp,
            )
        }
    }

    /**
     * Unlocks an encrypted container with the user's password (AES-256-GCM verification)
     * and returns a [StegoInspection.ReadyContainer] with all file metadata ready for selective extraction.
     */
    fun unlockEncryptedWav(
        wavFile: File,
        header: BldsHeader,
        password: String,
        cacheDir: File,
        isCancelled: () -> Boolean = { false },
        onProgress: (stage: String, progress: Float) -> Unit = { _, _ -> },
    ): StegoInspection.ReadyContainer {
        if (password.isEmpty()) {
            throw WrongPasswordOrCorruptedException("Introduce la contraseña para descifrar el contenedor.")
        }
        val wavInfo = WavFileEngine.parse(wavFile)
        val manifestTemp = extractAndDecodePayload(
            wavFile = wavFile,
            wavInfo = wavInfo,
            header = header,
            password = password,
            cacheDir = cacheDir,
            isCancelled = isCancelled,
            onProgress = onProgress,
        )
        val entries = try {
            parseManifest(manifestTemp)
        } catch (e: Exception) {
            manifestTemp.delete()
            throw WrongPasswordOrCorruptedException("Contraseña incorrecta o contenedor alterado.", e)
        }
        return StegoInspection.ReadyContainer(
            wavInfo = wavInfo,
            header = header,
            entries = entries,
            manifestTempFile = manifestTemp,
        )
    }

    /**
     * Extracts a single [HiddenFileEntry] from the decoded manifest temp file to [outputStream],
     * verifying its SHA-256 integrity hash on the fly.
     */
    fun extractEntryToStream(
        manifestTempFile: File,
        entry: HiddenFileEntry,
        outputStream: OutputStream,
        isCancelled: () -> Boolean = { false },
    ): ExtractionIntegrityResult {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(IO_BUFFER_BYTES)
        RandomAccessFile(manifestTempFile, "r").use { raf ->
            raf.seek(entry.dataOffsetInManifest)
            var remaining = entry.sizeBytes
            while (remaining > 0L) {
                if (isCancelled()) throw StegoException("Extracción cancelada por el usuario.")
                val toRead = remaining.coerceAtMost(buf.size.toLong()).toInt()
                val read = raf.read(buf, 0, toRead)
                if (read <= 0) {
                    throw StegoException("Fin inesperado al extraer '${entry.displayName}'.")
                }
                outputStream.write(buf, 0, read)
                digest.update(buf, 0, read)
                remaining -= read
            }
            outputStream.flush()
        }
        val actualHex = digest.digest().toHexString()
        return ExtractionIntegrityResult(
            entry = entry,
            actualSha256Hex = actualHex,
            verified = actualHex.equals(entry.sha256Hex, ignoreCase = true),
        )
    }

    private fun extractAndDecodePayload(
        wavFile: File,
        wavInfo: WavInfo,
        header: BldsHeader,
        password: String?,
        cacheDir: File,
        isCancelled: () -> Boolean = { false },
        onProgress: (stage: String, progress: Float) -> Unit = { _, _ -> },
    ): File {
        val extractedFile = File.createTempFile("balam_ext_", ".bin", cacheDir)
        val decryptedFile = File.createTempFile("balam_dec_", ".bin", cacheDir)
        val manifestFile = File.createTempFile("balam_man_", ".bin", cacheDir)

        try {
            onProgress("Extrayendo bits del audio WAV…", 0.05f)
            extractPayloadFromWav(
                wavFile = wavFile,
                wavInfo = wavInfo,
                lsbDepth = header.lsbDepth,
                payloadLength = header.payloadLength,
                outputFile = extractedFile,
                isCancelled = isCancelled,
            ) { frac ->
                onProgress("Extrayendo bits (${header.lsbDepth} LSB)…", 0.05f + frac * 0.45f)
            }

            var stageFile = extractedFile
            if (header.isEncrypted) {
                val pw = password ?: throw WrongPasswordOrCorruptedException("Se requiere contraseña.")
                onProgress("Verificando clave AES-256-GCM…", 0.55f)
                val pwChars = pw.toCharArray()
                try {
                    BalamCrypto.decryptFileToFile(
                        inputFile = stageFile,
                        outputFile = decryptedFile,
                        password = pwChars,
                        params = CryptoParams(
                            salt = header.salt,
                            iv = header.iv,
                            iterations = header.kdfIterations,
                        ),
                    ) { frac ->
                        if (isCancelled()) throw StegoException("Operación cancelada por el usuario.")
                        onProgress("Descifrando contenedor…", 0.55f + frac * 0.28f)
                    }
                } finally {
                    pwChars.fill('\u0000')
                }
                stageFile = decryptedFile
            }

            if (header.isCompressed) {
                onProgress("Descomprimiendo archivos…", 0.85f)
                try {
                    InflaterInputStream(BufferedInputStream(FileInputStream(stageFile), IO_BUFFER_BYTES)).use { inf ->
                        BufferedOutputStream(FileOutputStream(manifestFile), IO_BUFFER_BYTES).use { out ->
                            val buf = ByteArray(IO_BUFFER_BYTES)
                            while (true) {
                                if (isCancelled()) throw StegoException("Operación cancelada por el usuario.")
                                val r = inf.read(buf)
                                if (r <= 0) break
                                out.write(buf, 0, r)
                            }
                            out.flush()
                        }
                    }
                } catch (e: Exception) {
                    throw StegoException("Error al descomprimir el contenedor oculto.", e)
                }
            } else {
                FileInputStream(stageFile).use { input ->
                    BufferedOutputStream(FileOutputStream(manifestFile), IO_BUFFER_BYTES).use { out ->
                        input.copyTo(out, IO_BUFFER_BYTES)
                        out.flush()
                    }
                }
            }

            onProgress("Leyendo manifiesto y hashes SHA-256…", 0.96f)
            return manifestFile
        } catch (t: Throwable) {
            manifestFile.delete()
            throw t
        } finally {
            extractedFile.delete()
            decryptedFile.delete()
        }
    }

    private fun parseManifest(manifestFile: File): List<HiddenFileEntry> {
        val entries = mutableListOf<HiddenFileEntry>()
        val fileLen = manifestFile.length()
        RandomAccessFile(manifestFile, "r").use { raf ->
            if (fileLen < 8L) throw StegoException("Manifiesto oculto inválido.")
            val magicBytes = ByteArray(4)
            raf.readFully(magicBytes)
            if (String(magicBytes, Charsets.US_ASCII) != MANIFEST_MAGIC) {
                throw StegoException("Cabecera de manifiesto desconocida.")
            }
            val fileCount = raf.readInt()
            if (fileCount < 0 || fileCount > 50_000) {
                throw StegoException("Cantidad de archivos no válida en el manifiesto ($fileCount).")
            }
            for (i in 0 until fileCount) {
                val pathLen = raf.readInt()
                if (pathLen <= 0 || pathLen > 4096) {
                    throw StegoException("Nombre de archivo corrupto en índice $i.")
                }
                val pathBytes = ByteArray(pathLen)
                raf.readFully(pathBytes)
                val relPath = FormatUtils.sanitizeRelativePath(String(pathBytes, Charsets.UTF_8))
                val size = raf.readLong()
                if (size < 0L || raf.filePointer + 32L + size > fileLen) {
                    throw StegoException("Tamaño truncado para '$relPath'.")
                }
                val hashBytes = ByteArray(32)
                raf.readFully(hashBytes)
                val dataOffset = raf.filePointer
                raf.seek(dataOffset + size)
                entries.add(
                    HiddenFileEntry(
                        index = i,
                        relativePath = relPath,
                        sizeBytes = size,
                        sha256Hex = hashBytes.toHexString(),
                        dataOffsetInManifest = dataOffset,
                    ),
                )
            }
        }
        return entries
    }

    private fun embedStreamIntoWav(
        carrierWav: File,
        wavInfo: WavInfo,
        outputWav: File,
        headerBytes: ByteArray,
        payloadFile: File,
        lsbDepth: Int,
        isCancelled: () -> Boolean,
        onProgress: (Float) -> Unit,
    ) {
        val bps = wavInfo.bytesPerSample
        val headerBits = BitReaderFromBytes(headerBytes)
        val payloadReader = BitReaderFromFile(payloadFile)
        val totalSamples = wavInfo.totalSamples
        val dataEnd = wavInfo.dataOffset + wavInfo.dataSize
        val maskClearPayload = (0xFF shl lsbDepth) and 0xFF
        val maskClearHeader = 0xFE

        val blockFrames = 4096
        val sampleBuf = ByteArray(blockFrames * bps)

        try {
            BufferedInputStream(FileInputStream(carrierWav), IO_BUFFER_BYTES).use { input ->
                BufferedOutputStream(FileOutputStream(outputWav), IO_BUFFER_BYTES).use { out ->
                    // 1. Copy everything before the 'data' chunk verbatim
                    copyExact(input, out, wavInfo.dataOffset)

                    // 2. Process PCM samples streaming block by block
                    var sampleIndex = 0L
                    var remainingDataBytes = wavInfo.dataSize
                    val progressInterval = (totalSamples / 40L).coerceAtLeast(10_000L)
                    var lastReported = 0L

                    while (remainingDataBytes > 0L) {
                        if (isCancelled()) throw StegoException("Operación cancelada por el usuario.")
                        val toRead = remainingDataBytes.coerceAtMost(sampleBuf.size.toLong()).toInt()
                        // Ensure reading full samples
                        val alignedToRead = if (toRead >= bps) (toRead / bps) * bps else toRead
                        val read = readFullyUpTo(input, sampleBuf, alignedToRead)
                        if (read <= 0) break

                        val samplesInChunk = read / bps
                        for (s in 0 until samplesInChunk) {
                            val offset = s * bps
                            val b0 = sampleBuf[offset].toInt() and 0xFF
                            if (sampleIndex < BldsHeader.HEADER_SAMPLES) {
                                val bit = headerBits.nextBits(1)
                                sampleBuf[offset] = ((b0 and maskClearHeader) or bit).toByte()
                            } else if (!payloadReader.isExhausted) {
                                val bits = payloadReader.nextBits(lsbDepth)
                                sampleBuf[offset] = ((b0 and maskClearPayload) or bits).toByte()
                            }
                            sampleIndex++
                        }

                        out.write(sampleBuf, 0, read)
                        remainingDataBytes -= read

                        if (sampleIndex - lastReported >= progressInterval || remainingDataBytes == 0L) {
                            lastReported = sampleIndex
                            onProgress((sampleIndex.toFloat() / totalSamples.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f))
                        }
                    }

                    // 3. Copy any trailing chunks after 'data' (metadata, LIST, id3, etc.)
                    val trailingBytes = wavInfo.totalFileSize - dataEnd
                    if (trailingBytes > 0L) {
                        copyExact(input, out, trailingBytes)
                    }
                    out.flush()
                }
            }
        } finally {
            payloadReader.close()
        }
    }

    private fun readHeaderBytes(wavFile: File, wavInfo: WavInfo): ByteArray {
        val bps = wavInfo.bytesPerSample
        val headerSampleBytes = (BldsHeader.HEADER_SAMPLES * bps).toInt()
        val buf = ByteArray(headerSampleBytes)
        RandomAccessFile(wavFile, "r").use { raf ->
            raf.seek(wavInfo.dataOffset)
            raf.readFully(buf)
        }
        val writer = BitAccumulator(BldsHeader.HEADER_BYTES)
        for (i in 0 until BldsHeader.HEADER_SAMPLES.toInt()) {
            val bit = buf[i * bps].toInt() and 0x01
            writer.pushBits(bit, 1)
        }
        return writer.toByteArray()
    }

    private fun extractPayloadFromWav(
        wavFile: File,
        wavInfo: WavInfo,
        lsbDepth: Int,
        payloadLength: Long,
        outputFile: File,
        isCancelled: () -> Boolean,
        onProgress: (Float) -> Unit,
    ) {
        val bps = wavInfo.bytesPerSample
        val payloadMask = (1 shl lsbDepth) - 1
        val payloadStartOffset = wavInfo.dataOffset + (BldsHeader.HEADER_SAMPLES * bps)
        val totalPayloadSamples = ((payloadLength * 8L) + lsbDepth - 1L) / lsbDepth
        val chunkBuf = ByteArray(4096 * bps)

        RandomAccessFile(wavFile, "r").use { raf ->
            raf.seek(payloadStartOffset)
            BufferedOutputStream(FileOutputStream(outputFile), IO_BUFFER_BYTES).use { out ->
                val outBuf = ByteArray(IO_BUFFER_BYTES)
                var outPos = 0
                var bitAcc = 0
                var bitCount = 0
                var bytesWritten = 0L
                var samplesProcessed = 0L

                while (bytesWritten < payloadLength) {
                    if (isCancelled()) throw StegoException("Operación cancelada por el usuario.")
                    val samplesRemaining = totalPayloadSamples - samplesProcessed
                    val bytesToRead = (samplesRemaining * bps).coerceAtMost(chunkBuf.size.toLong()).toInt()
                    if (bytesToRead <= 0) break
                    val read = raf.read(chunkBuf, 0, bytesToRead)
                    if (read <= 0) {
                        throw StegoException("Fin inesperado del archivo WAV al extraer datos.")
                    }
                    val samplesInChunk = read / bps
                    for (s in 0 until samplesInChunk) {
                        if (bytesWritten >= payloadLength) break
                        val value = chunkBuf[s * bps].toInt() and payloadMask
                        bitAcc = (bitAcc shl lsbDepth) or value
                        bitCount += lsbDepth
                        while (bitCount >= 8 && bytesWritten < payloadLength) {
                            bitCount -= 8
                            val byteVal = (bitAcc ushr bitCount) and 0xFF
                            outBuf[outPos++] = byteVal.toByte()
                            bytesWritten++
                            if (outPos == outBuf.size) {
                                out.write(outBuf, 0, outPos)
                                outPos = 0
                            }
                        }
                        samplesProcessed++
                    }
                    onProgress((bytesWritten.toFloat() / payloadLength.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f))
                }
                if (outPos > 0) {
                    out.write(outBuf, 0, outPos)
                }
                out.flush()
            }
        }
    }

    private fun copyExact(input: InputStream, out: OutputStream, byteCount: Long) {
        val buf = ByteArray(IO_BUFFER_BYTES)
        var remaining = byteCount
        while (remaining > 0L) {
            val toRead = remaining.coerceAtMost(buf.size.toLong()).toInt()
            val read = input.read(buf, 0, toRead)
            if (read <= 0) throw StegoException("El archivo WAV está truncado.")
            out.write(buf, 0, read)
            remaining -= read
        }
    }

    private fun readFullyUpTo(input: InputStream, buf: ByteArray, length: Int): Int {
        var total = 0
        while (total < length) {
            val r = input.read(buf, total, length - total)
            if (r <= 0) break
            total += r
        }
        return total
    }

    private class BitReaderFromBytes(private val data: ByteArray) {
        private var byteIndex = 0
        private var bitOffset = 0 // 0..7 from MSB

        fun nextBits(count: Int): Int {
            var result = 0
            repeat(count) {
                result = result shl 1
                if (byteIndex < data.size) {
                    val bit = (data[byteIndex].toInt() ushr (7 - bitOffset)) and 1
                    result = result or bit
                    bitOffset++
                    if (bitOffset == 8) {
                        bitOffset = 0
                        byteIndex++
                    }
                }
            }
            return result
        }
    }

    private class BitReaderFromFile(file: File) {
        private val input = BufferedInputStream(FileInputStream(file), IO_BUFFER_BYTES)
        private var currentByte = input.read()
        private var bitOffset = 0
        var isExhausted: Boolean = currentByte < 0
            private set

        fun nextBits(count: Int): Int {
            var result = 0
            repeat(count) {
                result = result shl 1
                if (currentByte >= 0) {
                    val bit = (currentByte ushr (7 - bitOffset)) and 1
                    result = result or bit
                    bitOffset++
                    if (bitOffset == 8) {
                        bitOffset = 0
                        currentByte = input.read()
                        if (currentByte < 0) isExhausted = true
                    }
                }
            }
            return result
        }

        fun close() {
            runCatching { input.close() }
        }
    }

    private class BitAccumulator(expectedBytes: Int) {
        private val out = ByteArray(expectedBytes)
        private var outPos = 0
        private var acc = 0
        private var count = 0

        fun pushBits(value: Int, bits: Int) {
            acc = (acc shl bits) or (value and ((1 shl bits) - 1))
            count += bits
            while (count >= 8 && outPos < out.size) {
                count -= 8
                out[outPos++] = ((acc ushr count) and 0xFF).toByte()
            }
        }

        fun toByteArray(): ByteArray = out
    }
}
