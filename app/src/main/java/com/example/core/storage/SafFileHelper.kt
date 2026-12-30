package com.example.core.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.example.core.util.FormatUtils
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream

data class SelectedSafFile(
    val uri: Uri,
    val relativePath: String,
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String,
)

object SafFileHelper {
    private const val IO_BUFFER = 64 * 1024

    fun queryDisplayName(context: Context, uri: Uri): String {
        if (uri.scheme == "file") {
            return uri.lastPathSegment ?: "archivo"
        }
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "archivo"
    }

    fun queryFileSize(context: Context, uri: Uri): Long {
        if (uri.scheme == "file") {
            return File(uri.path ?: return 0L).length()
        }
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else -1L
                } else {
                    -1L
                }
            }
        }.getOrNull()?.takeIf { it >= 0L } ?: runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        }.getOrDefault(0L).coerceAtLeast(0L)
    }

    fun queryMimeType(context: Context, uri: Uri, fileName: String): String {
        val resolverType = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (!resolverType.isNullOrBlank()) return resolverType
        val ext = FormatUtils.extractExtension(fileName)
        if (ext.isNotEmpty()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
        }
        return "application/octet-stream"
    }

    fun describeUri(context: Context, uri: Uri, baseFolderPrefix: String = ""): SelectedSafFile {
        val name = queryDisplayName(context, uri)
        val size = queryFileSize(context, uri)
        val mime = queryMimeType(context, uri, name)
        val rel = if (baseFolderPrefix.isBlank()) name else "$baseFolderPrefix/$name"
        return SelectedSafFile(
            uri = uri,
            relativePath = FormatUtils.sanitizeRelativePath(rel),
            displayName = name,
            sizeBytes = size,
            mimeType = mime,
        )
    }

    /**
     * Recursively enumerates all files inside a SAF tree URI, preserving folder structure.
     */
    fun collectFilesFromTree(context: Context, treeUri: Uri): List<SelectedSafFile> {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return emptyList()
        val rootName = FormatUtils.sanitizeRelativePath(root.name ?: "carpeta")
        val collected = mutableListOf<SelectedSafFile>()

        fun walk(dir: DocumentFile, prefix: String) {
            for (child in dir.listFiles()) {
                val childName = child.name ?: continue
                if (child.isDirectory) {
                    walk(child, "$prefix/$childName")
                } else if (child.isFile) {
                    collected.add(
                        SelectedSafFile(
                            uri = child.uri,
                            relativePath = FormatUtils.sanitizeRelativePath("$prefix/$childName"),
                            displayName = childName,
                            sizeBytes = child.length().coerceAtLeast(0L),
                            mimeType = child.type ?: queryMimeType(context, child.uri, childName),
                        ),
                    )
                }
            }
        }
        walk(root, rootName)
        return collected
    }

    fun copyUriToFile(
        context: Context,
        uri: Uri,
        destFile: File,
        isCancelled: () -> Boolean = { false },
    ): File {
        context.contentResolver.openInputStream(uri)?.use { input ->
            BufferedOutputStream(FileOutputStream(destFile), IO_BUFFER).use { out ->
                val buf = ByteArray(IO_BUFFER)
                while (true) {
                    if (isCancelled()) {
                        destFile.delete()
                        throw IllegalStateException("Copia cancelada por el usuario.")
                    }
                    val r = input.read(buf)
                    if (r <= 0) break
                    out.write(buf, 0, r)
                }
                out.flush()
            }
        } ?: throw IllegalStateException("No se pudo abrir el archivo seleccionado.")
        return destFile
    }

    fun copyFileToUri(context: Context, sourceFile: File, destUri: Uri) {
        context.contentResolver.openOutputStream(destUri, "wt")?.use { out ->
            FileInputStream(sourceFile).use { input ->
                input.copyTo(out, IO_BUFFER)
                out.flush()
            }
        } ?: throw IllegalStateException("No se pudo escribir en la ubicación de destino.")
    }

    /**
     * Creates or opens a DocumentFile output stream inside [treeUri], recreating nested
     * subdirectories from [relativePath] automatically.
     */
    fun openTreeOutputStream(
        context: Context,
        treeUri: Uri,
        relativePath: String,
    ): Pair<DocumentFile, OutputStream> {
        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IllegalStateException("La carpeta de destino no es válida.")
        val safePath = FormatUtils.sanitizeRelativePath(relativePath)
        val segments = safePath.split('/')
        var currentDir = root
        for (i in 0 until segments.lastIndex) {
            val folderName = segments[i]
            val existing = currentDir.findFile(folderName)
            currentDir = if (existing != null && existing.isDirectory) {
                existing
            } else {
                currentDir.createDirectory(folderName)
                    ?: throw IllegalStateException("No se pudo crear la carpeta '$folderName'.")
            }
        }
        val fileName = segments.last()
        val ext = FormatUtils.extractExtension(fileName)
        val mime = if (ext.isNotEmpty()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        } else {
            "application/octet-stream"
        }
        val existingFile = currentDir.findFile(fileName)
        val targetDoc = if (existingFile != null && existingFile.isFile) {
            existingFile
        } else {
            currentDir.createFile(mime, fileName)
                ?: throw IllegalStateException("No se pudo crear '$fileName' en el destino.")
        }
        val os = context.contentResolver.openOutputStream(targetDoc.uri, "wt")
            ?: throw IllegalStateException("No se pudo abrir el flujo de escritura para '$fileName'.")
        return targetDoc to os
    }

    fun takePersistableReadPermission(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    fun takePersistableReadWritePermission(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
    }

    fun shareAudioFile(context: Context, uri: Uri, fileName: String) {
        val shareUri = if (uri.scheme == "file") {
            val f = File(uri.path ?: return)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
        } else {
            uri
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_TITLE, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Compartir $fileName")
        context.startActivity(chooser)
    }

    fun getAppLibraryDir(context: Context): File {
        return File(context.filesDir, "balam_wav_library").apply {
            if (!exists()) mkdirs()
        }
    }
}
