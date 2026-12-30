package com.example.music.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class ScanResult(
    val tracks: List<MusicTrackEntity>,
    val permissionGranted: Boolean,
    val errorMessage: String? = null,
)

object MediaStoreScanner {

    val SUPPORTED_EXTENSIONS = setOf("mp3", "wav", "flac", "m4a", "aac", "ogg", "opus", "wma")

    private val EXCLUDED_EXTENSIONS = setOf("tmp", "part", "partial", "download", "crdownload", "bak")

    fun requiredAudioPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    fun hasAudioPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, requiredAudioPermission()) ==
            PackageManager.PERMISSION_GRANTED

    fun isTrackInFolder(
        trackFolderPath: String,
        targetFolderPath: String,
        includeSubfolders: Boolean,
    ): Boolean {
        val normTrack = trackFolderPath.trimEnd('/')
        val normTarget = targetFolderPath.trimEnd('/')
        if (normTarget.isEmpty()) return false
        return if (includeSubfolders) {
            normTrack == normTarget || normTrack.startsWith("$normTarget/")
        } else {
            normTrack == normTarget
        }
    }

    fun isFolderExcluded(
        folderPath: String,
        excludedFolders: List<ExcludedFolderEntity>,
    ): Boolean {
        return excludedFolders.any { ex ->
            isTrackInFolder(folderPath, ex.folderPath, ex.includeSubfolders)
        }
    }

    fun isTrackAllowed(
        contentUri: String,
        mediaId: Long,
        filePath: String,
        allowedTracks: List<AllowedTrackEntity>,
    ): Boolean {
        return allowedTracks.any { al ->
            al.contentUri == contentUri ||
                (al.mediaId > 0L && al.mediaId == mediaId) ||
                (al.filePath.isNotBlank() && filePath.isNotBlank() && al.filePath == filePath)
        }
    }

    fun isTrackExcluded(
        contentUri: String,
        mediaId: Long,
        filePath: String,
        excludedTracks: List<ExcludedTrackEntity>,
    ): Boolean {
        return excludedTracks.any { ex ->
            ex.contentUri == contentUri ||
                (ex.mediaId > 0L && ex.mediaId == mediaId) ||
                (ex.filePath.isNotBlank() && filePath.isNotBlank() && ex.filePath == filePath)
        }
    }

    suspend fun scanDeviceAudio(
        context: Context,
        excludedFolders: Set<String> = emptySet(),
        excludedTracks: List<ExcludedTrackEntity> = emptyList(),
        excludedFolderEntities: List<ExcludedFolderEntity> = emptyList(),
        allowedTracks: List<AllowedTrackEntity> = emptyList(),
    ): ScanResult = withContext(Dispatchers.IO) {
        if (!hasAudioPermission(context)) {
            return@withContext ScanResult(emptyList(), permissionGranted = false)
        }

        val tracks = mutableListOf<MusicTrackEntity>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projectionList = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DATA,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.Audio.Media.RELATIVE_PATH)
            projectionList.add(MediaStore.Audio.Media.IS_PENDING)
        }

        val selection = "${MediaStore.Audio.Media.DURATION} >= 1000 AND ${MediaStore.Audio.Media.SIZE} >= 4096"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        try {
            context.contentResolver.query(
                collection,
                projectionList.toTypedArray(),
                selection,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val dateCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1
                val pendingCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.IS_PENDING)
                } else -1

                while (cursor.moveToNext()) {
                    if (pendingCol >= 0 && cursor.getInt(pendingCol) == 1) continue

                    val id = cursor.getLong(idCol)
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    val rawName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    val fileName = rawName.ifBlank { File(filePath).name }.ifBlank { "audio_$id" }
                    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    if (ext in EXCLUDED_EXTENSIONS) continue

                    val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                    val format = resolveFormat(ext, mimeType) ?: continue

                    val durationMs = if (durCol >= 0) cursor.getLong(durCol) else 0L
                    val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    if (durationMs < 1000L || sizeBytes < 4096L) continue

                    val relPath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty().trimEnd('/') else ""
                    val folderPath = resolveFolderPath(filePath, relPath)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id,
                    ).toString()

                    // Individual omission ALWAYS takes precedence
                    if (excludedTracks.isNotEmpty() && isTrackExcluded(contentUri, id, filePath, excludedTracks)) {
                        continue
                    }

                    // Folder omission (exact or subfolder prefix) unless explicitly allowed individually
                    val folderBlockedBySet = folderPath in excludedFolders
                    val folderBlockedByEntity = excludedFolderEntities.isNotEmpty() &&
                        isFolderExcluded(folderPath, excludedFolderEntities)
                    if (folderBlockedBySet || folderBlockedByEntity) {
                        val explicitlyAllowed = allowedTracks.isNotEmpty() &&
                            isTrackAllowed(contentUri, id, filePath, allowedTracks)
                        if (!explicitlyAllowed) continue
                    }

                    val folderName = folderPath
                        .trimEnd('/')
                        .substringAfterLast('/')
                        .ifBlank { "Almacenamiento" }

                    val rawTitle = if (titleCol >= 0) cursor.getString(titleCol).orEmpty() else ""
                    val title = rawTitle.takeIf { it.isNotBlank() }
                        ?: fileName.substringBeforeLast('.')

                    val rawArtist = if (artistCol >= 0) cursor.getString(artistCol).orEmpty() else ""
                    val artist = cleanMetadataTag(rawArtist, "Artista desconocido")

                    val rawAlbum = if (albumCol >= 0) cursor.getString(albumCol).orEmpty() else ""
                    val album = cleanMetadataTag(rawAlbum, "Álbum desconocido")

                    val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol) else 0L
                    val dateAddedSec = if (dateCol >= 0) cursor.getLong(dateCol) else 0L

                    tracks.add(
                        MusicTrackEntity(
                            contentUri = contentUri,
                            mediaId = id,
                            filePath = filePath,
                            fileName = fileName,
                            folderPath = folderPath,
                            folderName = folderName,
                            title = title,
                            artist = artist,
                            album = album,
                            durationMs = durationMs,
                            dateAddedSec = dateAddedSec,
                            sizeBytes = sizeBytes,
                            mimeType = mimeType.ifBlank { "audio/$ext" },
                            format = format,
                            albumId = albumId,
                        ),
                    )
                }
            }
            ScanResult(tracks = tracks, permissionGranted = true)
        } catch (se: SecurityException) {
            ScanResult(emptyList(), permissionGranted = false, errorMessage = "Permiso de audio no concedido.")
        } catch (e: Exception) {
            ScanResult(
                tracks = emptyList(),
                permissionGranted = true,
                errorMessage = "No se pudo escanear la biblioteca: ${e.localizedMessage ?: "error desconocido"}",
            )
        }
    }

    fun resolveFormat(extension: String, mimeType: String): String? {
        val ext = extension.lowercase(Locale.ROOT)
        if (ext in SUPPORTED_EXTENSIONS) return ext.uppercase(Locale.ROOT)
        val mime = mimeType.lowercase(Locale.ROOT)
        return when {
            mime == "audio/mpeg" || mime == "audio/mp3" -> "MP3"
            mime == "audio/wav" || mime == "audio/x-wav" || mime == "audio/wave" -> "WAV"
            mime == "audio/flac" || mime == "audio/x-flac" -> "FLAC"
            mime == "audio/mp4" || mime == "audio/m4a" || mime == "audio/x-m4a" -> "M4A"
            mime == "audio/aac" || mime == "audio/aac-adts" -> "AAC"
            mime == "audio/ogg" || mime == "application/ogg" || mime == "audio/vorbis" -> "OGG"
            mime == "audio/opus" -> "OPUS"
            mime == "audio/x-ms-wma" || mime == "audio/wma" -> "WMA"
            else -> null
        }
    }

    private fun resolveFolderPath(filePath: String, relativePath: String): String {
        if (filePath.isNotBlank()) {
            val parent = File(filePath).parent
            if (!parent.isNullOrBlank()) return parent
        }
        if (relativePath.isNotBlank()) return relativePath
        return "Dispositivo"
    }

    private fun cleanMetadataTag(value: String, fallback: String): String {
        val trimmed = value.trim()
        return if (trimmed.isEmpty() || trimmed.equals("<unknown>", ignoreCase = true)) {
            fallback
        } else {
            trimmed
        }
    }
}
