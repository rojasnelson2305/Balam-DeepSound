package com.example.core.wav

import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

class InvalidWavException(message: String) : IOException(message)

data class WavInfo(
    val audioFormat: Int,
    val channels: Int,
    val sampleRate: Int,
    val byteRate: Int,
    val blockAlign: Int,
    val bitsPerSample: Int,
    val dataOffset: Long,
    val dataSize: Long,
    val totalFileSize: Long,
    val isExtensiblePcm: Boolean = false,
) {
    val bytesPerSample: Int get() = (bitsPerSample + 7) / 8
    val totalSamples: Long get() = if (bytesPerSample > 0) dataSize / bytesPerSample else 0L
    val durationMs: Long
        get() = if (byteRate > 0) (dataSize * 1000L) / byteRate.toLong() else 0L

    val isPcmSupported: Boolean
        get() = (audioFormat == FORMAT_PCM || isExtensiblePcm) &&
            bitsPerSample in listOf(8, 16, 24, 32) &&
            channels in 1..8 &&
            sampleRate in 8000..192000 &&
            dataSize > 0

    fun capacityBytes(lsbDepth: Int, reservedHeaderSamples: Long = HEADER_RESERVED_SAMPLES): Long {
        if (!isPcmSupported || lsbDepth !in 1..4) return 0L
        val usableSamples = (totalSamples - reservedHeaderSamples).coerceAtLeast(0L)
        return (usableSamples * lsbDepth.toLong()) / 8L
    }

    companion object {
        const val FORMAT_PCM = 1
        const val FORMAT_EXTENSIBLE = 0xFFFE
        const val HEADER_RESERVED_SAMPLES = 512L // 64-byte BLDS header at 1 LSB/sample
    }
}

object WavFileEngine {
    // Subformat GUID for KSDATAFORMAT_SUBTYPE_PCM in little-endian byte order
    private val PCM_SUBFORMAT_GUID = byteArrayOf(
        0x01, 0x00, 0x00, 0x00,
        0x00, 0x00, 0x10, 0x00,
        0x80.toByte(), 0x00,
        0x00, 0xAA.toByte(), 0x00, 0x38, 0x9B.toByte(), 0x71,
    )

    fun parse(file: File): WavInfo {
        if (!file.exists() || !file.isFile) {
            throw InvalidWavException("El archivo WAV no existe o no es accesible.")
        }
        val fileLen = file.length()
        if (fileLen < 44L) {
            throw InvalidWavException("Archivo WAV demasiado pequeño o dañado (${fileLen} bytes).")
        }

        RandomAccessFile(file, "r").use { raf ->
            val riffHeader = ByteArray(12)
            raf.readFully(riffHeader)
            val riffId = String(riffHeader, 0, 4, Charsets.US_ASCII)
            val waveId = String(riffHeader, 8, 4, Charsets.US_ASCII)
            if (riffId != "RIFF" || waveId != "WAVE") {
                throw InvalidWavException("El archivo no es un contenedor RIFF/WAVE válido.")
            }

            var audioFormat = -1
            var channels = 0
            var sampleRate = 0
            var byteRate = 0
            var blockAlign = 0
            var bitsPerSample = 0
            var isExtensiblePcm = false
            var fmtFound = false
            var dataOffset = -1L
            var dataSize = 0L

            var cursor = 12L
            val chunkHeader = ByteArray(8)
            while (cursor + 8L <= fileLen) {
                raf.seek(cursor)
                val read = raf.read(chunkHeader)
                if (read < 8) break

                val chunkId = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                val chunkSize = ByteBuffer.wrap(chunkHeader, 4, 4)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .int.toLong() and 0xFFFFFFFFL

                val chunkDataStart = cursor + 8L
                if (chunkDataStart > fileLen) {
                    throw InvalidWavException("Cabecera de bloque WAV corrupta en offset $cursor.")
                }

                when (chunkId) {
                    "fmt " -> {
                        if (chunkSize < 16L || chunkDataStart + chunkSize > fileLen) {
                            throw InvalidWavException("Bloque 'fmt ' inválido o truncado.")
                        }
                        val fmtBytes = ByteArray(chunkSize.toInt().coerceAtMost(64))
                        raf.seek(chunkDataStart)
                        raf.readFully(fmtBytes)
                        val bb = ByteBuffer.wrap(fmtBytes).order(ByteOrder.LITTLE_ENDIAN)
                        audioFormat = bb.short.toInt() and 0xFFFF
                        channels = bb.short.toInt() and 0xFFFF
                        sampleRate = bb.int
                        byteRate = bb.int
                        blockAlign = bb.short.toInt() and 0xFFFF
                        bitsPerSample = bb.short.toInt() and 0xFFFF

                        if (audioFormat == WavInfo.FORMAT_EXTENSIBLE && fmtBytes.size >= 40) {
                            val subFormat = fmtBytes.copyOfRange(24, 40)
                            isExtensiblePcm = subFormat.contentEquals(PCM_SUBFORMAT_GUID)
                        }
                        fmtFound = true
                    }

                    "data" -> {
                        dataOffset = chunkDataStart
                        // Clamp to actual file length if a recorder wrote a slightly stale size
                        val available = (fileLen - chunkDataStart).coerceAtLeast(0L)
                        dataSize = if (chunkSize in 1L..available) chunkSize else available
                        if (fmtFound) break
                    }
                }

                val paddedSize = chunkSize + (chunkSize and 1L)
                val nextCursor = chunkDataStart + paddedSize
                if (nextCursor <= cursor) {
                    throw InvalidWavException("Tamaño de bloque WAV inválido.")
                }
                cursor = nextCursor
            }

            if (!fmtFound) {
                throw InvalidWavException("El archivo WAV no contiene un bloque 'fmt ' válido.")
            }
            if (dataOffset < 0L || dataSize <= 0L) {
                throw InvalidWavException("El archivo WAV no contiene datos de audio PCM.")
            }

            val info = WavInfo(
                audioFormat = audioFormat,
                channels = channels,
                sampleRate = sampleRate,
                byteRate = byteRate,
                blockAlign = blockAlign,
                bitsPerSample = bitsPerSample,
                dataOffset = dataOffset,
                dataSize = dataSize,
                totalFileSize = fileLen,
                isExtensiblePcm = isExtensiblePcm,
            )

            if (!info.isPcmSupported) {
                val fmtDesc = if (audioFormat == 3) "IEEE Float" else "formato #$audioFormat"
                throw InvalidWavException(
                    "Formato WAV no compatible ($fmtDesc, ${bitsPerSample}-bit, ${sampleRate} Hz). " +
                        "Usa el convertidor para obtener WAV PCM 16 o 24 bits.",
                )
            }
            return info
        }
    }

    fun buildPcmWavHeader(
        dataSizeBytes: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
    ): ByteArray {
        val bytesPerSample = bitsPerSample / 8
        val blockAlign = channels * bytesPerSample
        val byteRate = sampleRate * blockAlign
        val riffChunkSize = (36L + dataSizeBytes).coerceAtMost(0xFFFFFFFFL).toInt()
        val dataSizeInt = dataSizeBytes.coerceAtMost(0xFFFFFFFFL).toInt()

        return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(riffChunkSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM fmt chunk size
            putShort(WavInfo.FORMAT_PCM.toShort())
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSizeInt)
        }.array()
    }

    fun writePcmWavHeader(
        out: OutputStream,
        dataSizeBytes: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
    ) {
        out.write(buildPcmWavHeader(dataSizeBytes, sampleRate, channels, bitsPerSample))
    }

    fun finalizeWavHeader(
        wavFile: File,
        dataSizeBytes: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
    ) {
        RandomAccessFile(wavFile, "rw").use { raf ->
            raf.seek(0L)
            raf.write(buildPcmWavHeader(dataSizeBytes, sampleRate, channels, bitsPerSample))
        }
    }
}
