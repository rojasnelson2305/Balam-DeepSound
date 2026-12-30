package com.example.core.audio

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import com.example.core.wav.WavFileEngine
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

class AudioConversionException(message: String, cause: Throwable? = null) : IOException(message, cause)

data class ConversionOptions(
    val targetSampleRate: Int = 44100, // 44100 or 48000
    val targetBitDepth: Int = 16,      // 16 or 24
    val targetChannels: Int = 2,       // 1 (mono) or 2 (stereo)
)

data class ConversionResult(
    val outputFile: File,
    val originalSizeBytes: Long,
    val convertedSizeBytes: Long,
    val durationMs: Long,
    val sourceMimeType: String,
    val sourceSampleRate: Int,
    val sourceChannels: Int,
    val outputSampleRate: Int,
    val outputBitDepth: Int,
    val outputChannels: Int,
)

object AudioConverterEngine {
    private const val TIMEOUT_US = 15_000L
    private const val IO_BUFFER = 64 * 1024

    fun probeAudioInfo(inputFile: File): Triple<String, Long, Pair<Int, Int>> {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(inputFile.absolutePath)
            val trackIdx = findAudioTrack(extractor)
                ?: throw AudioConversionException("No se encontró ninguna pista de audio en este archivo.")
            val format = extractor.getTrackFormat(trackIdx)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: "audio/unknown"
            val durationMs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION) / 1000L
            } else {
                0L
            }
            val sr = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                44100
            }
            val ch = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else {
                2
            }
            Triple(mime, durationMs, sr to ch)
        } finally {
            extractor.release()
        }
    }

    /**
     * Converts any supported audio file (MP3, M4A, AAC, FLAC, OGG, OPUS, WAV, and WMA if supported
     * by device codecs) to uncompressed RIFF/WAVE PCM at the selected sample rate, bit depth, and channels.
     */
    fun convertToWav(
        inputFile: File,
        outputFile: File,
        options: ConversionOptions,
        isCancelled: () -> Boolean = { false },
        onProgress: (stage: String, progress: Float) -> Unit = { _, _ -> },
    ): ConversionResult {
        if (!inputFile.exists() || inputFile.length() == 0L) {
            throw AudioConversionException("El archivo de audio seleccionado está vacío o no existe.")
        }

        // Fast-path: if source is already a supported PCM WAV, decode directly with our own parser
        val wavFast = runCatching { WavFileEngine.parse(inputFile) }.getOrNull()
        if (wavFast != null) {
            return convertPcmWavDirectly(inputFile, wavFast, outputFile, options, isCancelled, onProgress)
        }

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var dataBytesWritten = 0L

        try {
            onProgress("Analizando pista de audio…", 0.04f)
            try {
                extractor.setDataSource(inputFile.absolutePath)
            } catch (e: Exception) {
                throw AudioConversionException(
                    "Formato de audio no compatible con este dispositivo (por ejemplo WMA sin códec).",
                    e,
                )
            }

            val trackIndex = findAudioTrack(extractor)
                ?: throw AudioConversionException("El archivo no contiene una pista de audio compatible.")
            extractor.selectTrack(trackIndex)

            val inputFormat = extractor.getTrackFormat(trackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: throw AudioConversionException("Tipo MIME de audio desconocido.")
            val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else {
                0L
            }
            val srcSampleRateInit = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                options.targetSampleRate
            }
            val srcChannelsInit = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else {
                options.targetChannels
            }

            codec = try {
                MediaCodec.createDecoderByType(mime)
            } catch (e: Exception) {
                throw AudioConversionException(
                    "Este dispositivo no incluye un decodificador para '$mime'.",
                    e,
                )
            }

            codec.configure(inputFormat, null, null, 0)
            codec.start()

            var currentSampleRate = srcSampleRateInit
            var currentChannels = srcChannelsInit
            var currentEncoding = AudioFormat.ENCODING_PCM_16BIT

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val resampler = LinearPcmResampler(
                targetSampleRate = options.targetSampleRate,
                targetChannels = options.targetChannels,
                targetBitDepth = options.targetBitDepth,
            )

            onProgress("Decodificando a WAV PCM…", 0.08f)
            BufferedOutputStream(FileOutputStream(outputFile), IO_BUFFER).use { out ->
                // Write placeholder 44-byte header; finalized once total data bytes are known
                WavFileEngine.writePcmWavHeader(
                    out = out,
                    dataSizeBytes = 0L,
                    sampleRate = options.targetSampleRate,
                    channels = options.targetChannels,
                    bitsPerSample = options.targetBitDepth,
                )

                while (!outputDone) {
                    if (isCancelled()) throw AudioConversionException("Conversión cancelada por el usuario.")

                    if (!inputDone) {
                        val inIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                        if (inIndex >= 0) {
                            val inBuf = codec.getInputBuffer(inIndex)
                            if (inBuf != null) {
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                if (sampleSize < 0) {
                                    codec.queueInputBuffer(
                                        inIndex,
                                        0,
                                        0,
                                        0L,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                    )
                                    inputDone = true
                                } else {
                                    val presentationTimeUs = extractor.sampleTime
                                    codec.queueInputBuffer(
                                        inIndex,
                                        0,
                                        sampleSize,
                                        presentationTimeUs,
                                        0,
                                    )
                                    extractor.advance()
                                    if (durationUs > 0L && presentationTimeUs >= 0L) {
                                        val frac = (presentationTimeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 1f)
                                        onProgress("Convirtiendo audio…", 0.08f + frac * 0.87f)
                                    }
                                }
                            }
                        }
                    }

                    val outIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                    when {
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val fmt = codec.outputFormat
                            if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                currentSampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                currentChannels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                                fmt.containsKey(MediaFormat.KEY_PCM_ENCODING)
                            ) {
                                currentEncoding = fmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            }
                        }

                        outIndex >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIndex)
                            if (outBuf != null && bufferInfo.size > 0) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val decodedFloats = decodeToNormalizedInterleaved(
                                    buffer = outBuf,
                                    encoding = currentEncoding,
                                )
                                val written = resampler.processAndWrite(
                                    interleavedSamples = decodedFloats,
                                    srcSampleRate = currentSampleRate,
                                    srcChannels = currentChannels.coerceAtLeast(1),
                                    output = out,
                                )
                                dataBytesWritten += written
                            }
                            codec.releaseOutputBuffer(outIndex, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
                out.flush()
            }

            if (dataBytesWritten <= 0L) {
                throw AudioConversionException("La decodificación no produjo muestras de audio PCM.")
            }

            onProgress("Escribiendo cabecera RIFF/WAVE…", 0.97f)
            WavFileEngine.finalizeWavHeader(
                wavFile = outputFile,
                dataSizeBytes = dataBytesWritten,
                sampleRate = options.targetSampleRate,
                channels = options.targetChannels,
                bitsPerSample = options.targetBitDepth,
            )

            val outputWavInfo = WavFileEngine.parse(outputFile)
            onProgress("Conversión completada", 1f)

            return ConversionResult(
                outputFile = outputFile,
                originalSizeBytes = inputFile.length(),
                convertedSizeBytes = outputFile.length(),
                durationMs = outputWavInfo.durationMs,
                sourceMimeType = mime,
                sourceSampleRate = srcSampleRateInit,
                sourceChannels = srcChannelsInit,
                outputSampleRate = options.targetSampleRate,
                outputBitDepth = options.targetBitDepth,
                outputChannels = options.targetChannels,
            )
        } catch (t: Throwable) {
            outputFile.delete()
            if (t is AudioConversionException) throw t
            throw AudioConversionException("Error durante la conversión de audio: ${t.message}", t)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun convertPcmWavDirectly(
        inputFile: File,
        wavInfo: com.example.core.wav.WavInfo,
        outputFile: File,
        options: ConversionOptions,
        isCancelled: () -> Boolean,
        onProgress: (stage: String, progress: Float) -> Unit,
    ): ConversionResult {
        val bps = wavInfo.bytesPerSample
        val channels = wavInfo.channels
        val blockAlign = bps * channels
        val resampler = LinearPcmResampler(
            targetSampleRate = options.targetSampleRate,
            targetChannels = options.targetChannels,
            targetBitDepth = options.targetBitDepth,
        )
        var dataBytesWritten = 0L
        val readBuf = ByteArray(4096 * blockAlign.coerceAtLeast(1))

        try {
            onProgress("Reprocesando WAV PCM…", 0.08f)
            RandomAccessFile(inputFile, "r").use { raf ->
                raf.seek(wavInfo.dataOffset)
                BufferedOutputStream(FileOutputStream(outputFile), IO_BUFFER).use { out ->
                    WavFileEngine.writePcmWavHeader(
                        out = out,
                        dataSizeBytes = 0L,
                        sampleRate = options.targetSampleRate,
                        channels = options.targetChannels,
                        bitsPerSample = options.targetBitDepth,
                    )
                    var remaining = wavInfo.dataSize
                    while (remaining > 0L) {
                        if (isCancelled()) throw AudioConversionException("Conversión cancelada por el usuario.")
                        val toRead = remaining.coerceAtMost(readBuf.size.toLong()).toInt()
                        val aligned = if (toRead >= blockAlign) (toRead / blockAlign) * blockAlign else toRead
                        val read = raf.read(readBuf, 0, aligned)
                        if (read <= 0) break

                        val sampleCount = read / bps
                        val floats = FloatArray(sampleCount)
                        for (i in 0 until sampleCount) {
                            val off = i * bps
                            floats[i] = when (bps) {
                                1 -> ((readBuf[off].toInt() and 0xFF) - 128) / 128f
                                2 -> {
                                    val v = (readBuf[off].toInt() and 0xFF) or (readBuf[off + 1].toInt() shl 8)
                                    v.toShort().toFloat() / 32768f
                                }
                                3 -> {
                                    var v = (readBuf[off].toInt() and 0xFF) or
                                        ((readBuf[off + 1].toInt() and 0xFF) shl 8) or
                                        (readBuf[off + 2].toInt() shl 16)
                                    if ((v and 0x800000) != 0) v = v or -0x1000000
                                    v.toFloat() / 8388608f
                                }
                                else -> {
                                    val v = ByteBuffer.wrap(readBuf, off, 4).order(ByteOrder.LITTLE_ENDIAN).int
                                    v.toFloat() / 2147483648f
                                }
                            }
                        }

                        dataBytesWritten += resampler.processAndWrite(
                            interleavedSamples = floats,
                            srcSampleRate = wavInfo.sampleRate,
                            srcChannels = channels,
                            output = out,
                        )
                        remaining -= read
                        val frac = ((wavInfo.dataSize - remaining).toFloat() / wavInfo.dataSize.coerceAtLeast(1L).toFloat())
                        onProgress("Remuestreando WAV PCM…", 0.08f + frac * 0.87f)
                    }
                    out.flush()
                }
            }

            WavFileEngine.finalizeWavHeader(
                wavFile = outputFile,
                dataSizeBytes = dataBytesWritten,
                sampleRate = options.targetSampleRate,
                channels = options.targetChannels,
                bitsPerSample = options.targetBitDepth,
            )
            val outInfo = WavFileEngine.parse(outputFile)
            onProgress("Conversión completada", 1f)

            return ConversionResult(
                outputFile = outputFile,
                originalSizeBytes = inputFile.length(),
                convertedSizeBytes = outputFile.length(),
                durationMs = outInfo.durationMs,
                sourceMimeType = "audio/x-wav",
                sourceSampleRate = wavInfo.sampleRate,
                sourceChannels = wavInfo.channels,
                outputSampleRate = options.targetSampleRate,
                outputBitDepth = options.targetBitDepth,
                outputChannels = options.targetChannels,
            )
        } catch (t: Throwable) {
            outputFile.delete()
            if (t is AudioConversionException) throw t
            throw AudioConversionException("Error al reprocesar WAV: ${t.message}", t)
        }
    }

    private fun findAudioTrack(extractor: MediaExtractor): Int? {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return i
        }
        return null
    }

    private fun decodeToNormalizedInterleaved(buffer: ByteBuffer, encoding: Int): FloatArray {
        val le = buffer.slice().order(ByteOrder.LITTLE_ENDIAN)
        return when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val count = le.remaining() / 4
                FloatArray(count) { le.float.coerceIn(-1f, 1f) }
            }
            AudioFormat.ENCODING_PCM_8BIT -> {
                val count = le.remaining()
                FloatArray(count) { ((le.get().toInt() and 0xFF) - 128) / 128f }
            }
            else -> {
                // Default PCM 16-bit
                val count = le.remaining() / 2
                FloatArray(count) { (le.short.toFloat() / 32768f).coerceIn(-1f, 1f) }
            }
        }
    }

    /**
     * Stateful streaming linear resampler with channel downmix/upmix and 16/24-bit PCM encoding.
     */
    private class LinearPcmResampler(
        private val targetSampleRate: Int,
        private val targetChannels: Int,
        private val targetBitDepth: Int,
    ) {
        private var phase: Double = 0.0
        private var prevFrame: FloatArray? = null

        fun processAndWrite(
            interleavedSamples: FloatArray,
            srcSampleRate: Int,
            srcChannels: Int,
            output: BufferedOutputStream,
        ): Long {
            val safeSrcCh = srcChannels.coerceAtLeast(1)
            val frameCount = interleavedSamples.size / safeSrcCh
            if (frameCount == 0) return 0L

            val bytesPerSample = targetBitDepth / 8
            val step = srcSampleRate.toDouble() / targetSampleRate.toDouble()
            val outBytes = ByteArray(4096)
            var outPos = 0
            var totalWritten = 0L

            fun flushIfNeeded(needed: Int) {
                if (outPos + needed > outBytes.size) {
                    output.write(outBytes, 0, outPos)
                    totalWritten += outPos
                    outPos = 0
                }
            }

            fun writeSample(sample: Float) {
                val clamped = sample.coerceIn(-1f, 1f)
                flushIfNeeded(bytesPerSample)
                if (targetBitDepth == 24) {
                    val v = (clamped * 8_388_607f).roundToInt().coerceIn(-8_388_608, 8_388_607)
                    outBytes[outPos++] = (v and 0xFF).toByte()
                    outBytes[outPos++] = ((v ushr 8) and 0xFF).toByte()
                    outBytes[outPos++] = ((v ushr 16) and 0xFF).toByte()
                } else {
                    val v = (clamped * 32_767f).roundToInt().coerceIn(-32_768, 32_767)
                    outBytes[outPos++] = (v and 0xFF).toByte()
                    outBytes[outPos++] = ((v ushr 8) and 0xFF).toByte()
                }
            }

            val frameOut = FloatArray(targetChannels)
            fun mixChannelsAt(frameIdx: Int, frac: Float, prev: FloatArray?) {
                val base = frameIdx * safeSrcCh
                if (targetChannels == 1) {
                    var sum = 0f
                    for (c in 0 until safeSrcCh) {
                        val curr = interleavedSamples[base + c]
                        val p = if (frameIdx == 0 && prev != null && c < prev.size) prev[c]
                        else if (frameIdx > 0) interleavedSamples[base - safeSrcCh + c]
                        else curr
                        sum += p + (curr - p) * frac
                    }
                    frameOut[0] = sum / safeSrcCh
                } else {
                    // Stereo output
                    val leftCurr = interleavedSamples[base]
                    val rightCurr = if (safeSrcCh >= 2) interleavedSamples[base + 1] else leftCurr
                    val leftPrev = if (frameIdx == 0 && prev != null && prev.isNotEmpty()) prev[0]
                    else if (frameIdx > 0) interleavedSamples[base - safeSrcCh]
                    else leftCurr
                    val rightPrev = if (frameIdx == 0 && prev != null && prev.size >= 2) prev[1]
                    else if (frameIdx == 0 && prev != null && prev.isNotEmpty()) prev[0]
                    else if (frameIdx > 0 && safeSrcCh >= 2) interleavedSamples[base - safeSrcCh + 1]
                    else if (frameIdx > 0) interleavedSamples[base - safeSrcCh]
                    else rightCurr
                    frameOut[0] = leftPrev + (leftCurr - leftPrev) * frac
                    frameOut[1] = rightPrev + (rightCurr - rightPrev) * frac
                }
            }

            if (srcSampleRate == targetSampleRate) {
                for (f in 0 until frameCount) {
                    val base = f * safeSrcCh
                    if (targetChannels == 1) {
                        var sum = 0f
                        for (c in 0 until safeSrcCh) sum += interleavedSamples[base + c]
                        writeSample(sum / safeSrcCh)
                    } else {
                        val l = interleavedSamples[base]
                        val r = if (safeSrcCh >= 2) interleavedSamples[base + 1] else l
                        writeSample(l)
                        writeSample(r)
                    }
                }
            } else {
                while (phase < frameCount) {
                    val idx = phase.toInt().coerceIn(0, frameCount - 1)
                    val frac = (phase - idx).toFloat()
                    mixChannelsAt(idx, frac, prevFrame)
                    for (c in 0 until targetChannels) {
                        writeSample(frameOut[c])
                    }
                    phase += step
                }
                phase -= frameCount
            }

            // Save last frame for seamless boundary interpolation
            val lastStart = (frameCount - 1) * safeSrcCh
            prevFrame = FloatArray(safeSrcCh) { c -> interleavedSamples[lastStart + c] }

            if (outPos > 0) {
                output.write(outBytes, 0, outPos)
                totalWritten += outPos
            }
            return totalWritten
        }
    }
}
