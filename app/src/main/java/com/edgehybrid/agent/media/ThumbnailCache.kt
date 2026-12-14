package com.edgehybrid.agent.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import android.util.Size
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Disk-backed thumbnail cache keyed by media id, under `cacheDir/smart_album_thumbs`.
 *
 * Thumbnails are read from MediaStore via [android.content.ContentResolver.loadThumbnail] (API 29+),
 * downscaled, and written to cache so repeated searches and list scrolls do not re-decode the
 * original images. The OS may evict `cacheDir` under pressure, which is fine — entries rebuild.
 */
@Singleton
class ThumbnailCache @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val dir = File(context.cacheDir, DIR_NAME)

    /** Loads (or builds and caches) a thumbnail for [uri], keyed by [id]. */
    suspend fun load(uri: Uri, id: String, sizePx: Int = DEFAULT_SIZE): Bitmap? =
        withContext(Dispatchers.IO) {
            val file = fileFor(id)
            decodeFile(file)?.let { return@withContext it }

            val bitmap = buildThumbnail(uri, sizePx) ?: return@withContext null
            runCatching {
                if (!dir.exists()) dir.mkdirs()
                FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            }.onFailure { Log.w(TAG, "Failed to cache thumbnail for $id", it) }
            bitmap
        }

    suspend fun clear() = withContext(Dispatchers.IO) { dir.deleteRecursively() }

    /** Stores an in-memory bitmap (e.g. a generated demo image) under [id]. */
    suspend fun put(id: String, bitmap: Bitmap) = withContext(Dispatchers.IO) {
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            FileOutputStream(fileFor(id)).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        }.onFailure { Log.w(TAG, "Failed to store thumbnail for $id", it) }
    }

    /** Removes cache files older than [maxAgeMs]. Cheap enough to call on index runs. */
    suspend fun prune(maxAgeMs: Long = DEFAULT_MAX_AGE_MS) = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - maxAgeMs
        dir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
    }

    private fun fileFor(id: String): File =
        File(dir, "${id.hashCode().toUInt().toString(16)}.jpg")

    private fun decodeFile(file: File): Bitmap? =
        if (file.exists()) runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
        else null

    private fun buildThumbnail(uri: Uri, sizePx: Int): Bitmap? = runCatching {
        val size = Size(sizePx, sizePx)
        context.contentResolver.loadThumbnail(uri, size, null)
    }.recoverCatching {
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
    }.getOrNull()

    companion object {
        private const val TAG = "ThumbnailCache"
        private const val DIR_NAME = "smart_album_thumbs"
        private const val DEFAULT_SIZE = 384
        private const val DEFAULT_MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000
    }
}
