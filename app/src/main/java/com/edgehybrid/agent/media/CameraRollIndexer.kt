package com.edgehybrid.agent.media

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import com.edgehybrid.agent.rag.MediaPipeTextEmbedder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * Bulk camera-roll indexer, mirroring Gallery's Smart Album indexing worker.
 *
 * Walks MediaStore images newest-first, skips records already in the vector store (so runs are
 * incremental and resumable), embeds each thumbnail with EmbeddingGemma 2, and persists the vector.
 * Bounded by [maxImages] to keep a first run from churning the whole roll; re-running picks up
 * where the store left off.
 *
 * The class is driven by [SmartAlbumIndexWorker]; [index] additionally mirrors its progress into
 * [progress] so a foreground screen can render the same run.
 */
@Singleton
class CameraRollIndexer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: MediaSearchStore,
    private val thumbnails: ThumbnailCache,
    private val embedder: MediaPipeTextEmbedder,
) {

    data class Progress(
        val total: Int,
        val scanned: Int,
        val indexed: Int,
        val skipped: Int,
        val done: Boolean,
        val message: String,
    )

    private val _progress = MutableStateFlow(IDLE)
    val progress: StateFlow<Progress> = _progress.asStateFlow()

    fun hasPermission(): Boolean = granted(Manifest.permission.READ_MEDIA_IMAGES) || granted(PARTIAL)

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /**
     * Indexes up to [maxImages] camera-roll photos not already present.
     *
     * Every progress transition is published to [progress] and to [onProgress]. Cancellation
     * (e.g. WorkManager stopping the worker) propagates as a [kotlinx.coroutines.CancellationException].
     *
     * @param onProgress invoked on the calling coroutine for each transition; keep it cheap.
     */
    suspend fun index(
        maxImages: Int = MAX_IMAGES,
        onProgress: (Progress) -> Unit = {},
    ): Progress = withContext(Dispatchers.IO) {
        report(onProgress, IDLE.copy(done = false, message = "Scanning…"))

        if (!hasPermission()) {
            return@withContext report(onProgress, IDLE.copy(message = "Photo access not granted."))
        }

        val images = queryImages(maxImages)
        if (images.isEmpty()) {
            return@withContext report(onProgress, IDLE.copy(message = "No photos found."))
        }

        val existing = store.indexedIds()
        report(onProgress, Progress(images.size, 0, 0, 0, false, "Found ${images.size} photos."))

        var scanned = 0
        var indexed = 0
        var skipped = 0

        for (image in images) {
            coroutineContext.ensureActive()
            scanned++

            if (image.record.id in existing) {
                skipped++
                continue
            }

            val bitmap = thumbnails.load(Uri.parse(image.record.uri), image.record.id) ?: continue
            val vector = embedder.embedImage(bitmap)
            if (vector == null) {
                return@withContext report(
                    onProgress,
                    Progress(
                        images.size, scanned, indexed, skipped, true,
                        "Embedding model not loaded — load EmbeddingGemma 2 first.",
                    ),
                )
            }
            store.index(image.record, vector)
            indexed++

            report(
                onProgress,
                Progress(images.size, scanned, indexed, skipped, false, "Indexed $indexed / ${images.size}…"),
            )
        }

        thumbnails.prune()
        report(
            onProgress,
            Progress(images.size, scanned, indexed, skipped, true, "Indexed $indexed new photo(s), skipped $skipped."),
        )
    }

    private fun report(onProgress: (Progress) -> Unit, value: Progress): Progress {
        _progress.value = value
        onProgress(value)
        return value
    }

    private fun queryImages(limit: Int): List<Row> {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
        )
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val sort = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        val rows = mutableListOf<Row>()
        runCatching {
            context.contentResolver.query(collection, projection, null, null, sort)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                while (cursor.moveToNext() && rows.size < limit) {
                    val mediaId = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "photo-$mediaId"
                    val dateAdded = cursor.getLong(dateCol) * 1000L
                    val uri = ContentUris.withAppendedId(collection, mediaId).toString()
                    rows += Row(MediaRecord("$ID_PREFIX$mediaId", name, uri, dateAdded))
                }
            }
        }.onFailure { Log.w(TAG, "MediaStore query failed", it) }
        return rows
    }

    private data class Row(val record: MediaRecord)

    companion object {
        private const val TAG = "CameraRollIndexer"
        private const val ID_PREFIX = "photo:"
        const val MAX_IMAGES = 2000
        private val PARTIAL = Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED

        val IDLE = Progress(0, 0, 0, 0, done = true, message = "Idle.")
    }
}
