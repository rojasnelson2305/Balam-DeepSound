package com.example.music.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Collections

object AlbumArtLoader {
    private const val MAX_CACHE_BYTES = 16 * 1024 * 1024

    private val bitmapCache = object : LruCache<String, Bitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private val missingKeys: MutableSet<String> = Collections.synchronizedSet(HashSet())

    fun getCached(key: String): Bitmap? = bitmapCache.get(key)

    fun clearCache() {
        bitmapCache.evictAll()
        missingKeys.clear()
    }

    suspend fun loadAlbumArt(
        context: Context,
        trackUri: String,
        albumId: Long = 0L,
        sizePx: Int = 512,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = if (albumId > 0L) "album:$albumId" else "uri:$trackUri"
        bitmapCache.get(cacheKey)?.let { return@withContext it }
        if (missingKeys.contains(cacheKey)) return@withContext null

        val loaded = tryLoadThumbnail(context, trackUri, albumId, sizePx)
            ?: tryLoadEmbeddedArt(context, trackUri, sizePx)

        if (loaded != null) {
            bitmapCache.put(cacheKey, loaded)
        } else {
            missingKeys.add(cacheKey)
        }
        loaded
    }

    private fun tryLoadThumbnail(
        context: Context,
        trackUri: String,
        albumId: Long,
        sizePx: Int,
    ): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val targetUri = if (albumId > 0L) {
                ContentUris.withAppendedId(MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, albumId)
            } else {
                Uri.parse(trackUri)
            }
            context.contentResolver.loadThumbnail(targetUri, Size(sizePx, sizePx), null)
        }.getOrNull() ?: runCatching {
            context.contentResolver.loadThumbnail(Uri.parse(trackUri), Size(sizePx, sizePx), null)
        }.getOrNull()
    }

    private fun tryLoadEmbeddedArt(
        context: Context,
        trackUri: String,
        sizePx: Int,
    ): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, Uri.parse(trackUri))
            val bytes = retriever.embeddedPicture ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, sizePx)
            BitmapFactory.decodeByteArray(
                bytes,
                0,
                bytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample },
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun computeInSampleSize(width: Int, height: Int, reqSize: Int): Int {
        var inSampleSize = 1
        val maxDim = maxOf(width, height)
        if (maxDim > reqSize) {
            val half = maxDim / 2
            while (half / inSampleSize >= reqSize) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }
}
