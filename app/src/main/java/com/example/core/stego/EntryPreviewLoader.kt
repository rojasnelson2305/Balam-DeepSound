package com.example.core.stego

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.Locale

enum class HiddenFileCategory(val label: String) {
    IMAGE("Imagen"),
    VIDEO("Video"),
    PDF("PDF"),
    TEXT("Texto"),
    WORD("Documento"),
    EXCEL("Hoja de cálculo"),
    ARCHIVE("Comprimido"),
    AUDIO("Audio"),
    APK("APK"),
    OTHER("Archivo"),
}

object EntryPreviewLoader {
    private const val MAX_IN_MEMORY_IMAGE_BYTES = 16L * 1024L * 1024L
    private const val IO_BUFFER = 64 * 1024

    fun classifyExtension(extension: String): HiddenFileCategory {
        return when (extension.lowercase(Locale.ROOT).trimStart('.')) {
            "jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif" -> HiddenFileCategory.IMAGE
            "mp4", "mkv", "mov", "webm", "avi", "3gp", "m4v" -> HiddenFileCategory.VIDEO
            "pdf" -> HiddenFileCategory.PDF
            "txt", "md", "csv", "json", "xml", "log" -> HiddenFileCategory.TEXT
            "doc", "docx", "odt", "rtf" -> HiddenFileCategory.WORD
            "xls", "xlsx", "ods" -> HiddenFileCategory.EXCEL
            "zip", "rar", "7z", "tar", "gz", "bz2" -> HiddenFileCategory.ARCHIVE
            "mp3", "wav", "flac", "m4a", "aac", "ogg", "opus", "wma" -> HiddenFileCategory.AUDIO
            "apk" -> HiddenFileCategory.APK
            else -> HiddenFileCategory.OTHER
        }
    }

    /**
     * Loads a real thumbnail bitmap directly from the decoded manifest file bytes.
     * Supports images (downsampled via BitmapFactory) and videos (first frame via MediaMetadataRetriever).
     */
    fun loadThumbnail(
        manifestTempFile: File,
        entry: HiddenFileEntry,
        cacheDir: File,
        maxDimensionPx: Int = 256,
    ): Bitmap? {
        if (!manifestTempFile.exists() || entry.sizeBytes <= 0L) return null
        return when (classifyExtension(entry.extension)) {
            HiddenFileCategory.IMAGE -> decodeImageFromManifest(manifestTempFile, entry, cacheDir, maxDimensionPx)
            HiddenFileCategory.VIDEO -> decodeVideoFrameFromManifest(manifestTempFile, entry, cacheDir, maxDimensionPx)
            else -> null
        }
    }

    /**
     * Loads a larger real bitmap for full-screen inspection when the user taps an image preview.
     */
    fun loadFullImage(
        manifestTempFile: File,
        entry: HiddenFileEntry,
        cacheDir: File,
        maxDimensionPx: Int = 1600,
    ): Bitmap? {
        if (!manifestTempFile.exists() || entry.sizeBytes <= 0L) return null
        if (classifyExtension(entry.extension) != HiddenFileCategory.IMAGE) return null
        return decodeImageFromManifest(manifestTempFile, entry, cacheDir, maxDimensionPx)
    }

    private fun decodeImageFromManifest(
        manifestTempFile: File,
        entry: HiddenFileEntry,
        cacheDir: File,
        maxDimensionPx: Int,
    ): Bitmap? {
        return runCatching {
            if (entry.sizeBytes <= MAX_IN_MEMORY_IMAGE_BYTES) {
                val bytes = readEntryBytes(manifestTempFile, entry)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

                val opts = BitmapFactory.Options().apply {
                    inSampleSize = calculateInSampleSize(bounds, maxDimensionPx, maxDimensionPx)
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            } else {
                val ext = entry.extension.ifBlank { "img" }
                val tmp = File.createTempFile("balam_prev_img_", ".$ext", cacheDir)
                try {
                    copyEntryToFile(manifestTempFile, entry, tmp)
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(tmp.absolutePath, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = calculateInSampleSize(bounds, maxDimensionPx, maxDimensionPx)
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    BitmapFactory.decodeFile(tmp.absolutePath, opts)
                } finally {
                    tmp.delete()
                }
            }
        }.getOrNull()
    }

    private fun decodeVideoFrameFromManifest(
        manifestTempFile: File,
        entry: HiddenFileEntry,
        cacheDir: File,
        maxDimensionPx: Int,
    ): Bitmap? {
        val ext = entry.extension.ifBlank { "mp4" }
        val tmp = File.createTempFile("balam_prev_vid_", ".$ext", cacheDir)
        val retriever = MediaMetadataRetriever()
        return try {
            copyEntryToFile(manifestTempFile, entry, tmp)
            retriever.setDataSource(tmp.absolutePath)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    0L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    maxDimensionPx,
                    maxDimensionPx,
                )
            } else {
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
            tmp.delete()
        }
    }

    private fun readEntryBytes(manifestTempFile: File, entry: HiddenFileEntry): ByteArray {
        val size = entry.sizeBytes.toInt()
        val data = ByteArray(size)
        RandomAccessFile(manifestTempFile, "r").use { raf ->
            raf.seek(entry.dataOffsetInManifest)
            raf.readFully(data)
        }
        return data
    }

    private fun copyEntryToFile(manifestTempFile: File, entry: HiddenFileEntry, outFile: File) {
        val buf = ByteArray(IO_BUFFER)
        RandomAccessFile(manifestTempFile, "r").use { raf ->
            raf.seek(entry.dataOffsetInManifest)
            FileOutputStream(outFile).use { out ->
                var remaining = entry.sizeBytes
                while (remaining > 0L) {
                    val toRead = remaining.coerceAtMost(buf.size.toLong()).toInt()
                    val read = raf.read(buf, 0, toRead)
                    if (read <= 0) break
                    out.write(buf, 0, read)
                    remaining -= read
                }
                out.flush()
            }
        }
    }

    private fun calculateInSampleSize(
        options: BitmapFactory.Options,
        reqWidth: Int,
        reqHeight: Int,
    ): Int {
        val height = options.outHeight
        val width = options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }
}
