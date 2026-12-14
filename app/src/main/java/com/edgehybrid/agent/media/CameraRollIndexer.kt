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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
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

    fun hasPermission(): Boolean = granted(Manifest.permission.READ_MEDIA_IMAGES) || granted(PARTIAL)

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /**
     * Application-scoped runner state so indexing survives navigation away from the screen
     * (the previous UI-scoped coroutine was cancelled when the composable left composition).
     */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _progress = MutableStateFlow(IDLE)
    val progress: StateFlow<Progress> = _progress.asStateFlow()
    @Volatile private var job: Job? = null

    val isIndexing: Boolean get() = job?.isActive == true

    /** Starts a background indexing run, unless one is already active. Returns false if already running. */
    fun start(maxImages: Int = MAX_IMAGES): Boolean {
        if (job?.isActive == true) return false
        _progress.value = IDLE.copy(done = false, message = "Starting…")
        job = scope.launch {
            try {
                index(maxImages) { _progress.value = it }
            } catch (e: Exception) {
                Log.w(TAG, "Indexing run failed", e)
                _progress.value = IDLE.copy(done = true, message = "Indexing stopped: ${e.message}")
            }
        }
        return true
    }

    /**
     * Indexes up to [maxImages] camera-roll photos not already present.
     *
     * @param onProgress invoked on the calling coroutine for each transition; keep it cheap.
     */
    suspend fun index(
        maxImages: Int = MAX_IMAGES,
        onProgress: (Progress) -> Unit = {},
    ): Progress = withContext(Dispatchers.IO) {
        if (!hasPermission()) {
            return@withContext Progress(0, 0, 0, 0, true, "Photo access not granted.")
        }

        val images = queryImages(maxImages)
        if (images.isEmpty()) {
            return@withContext Progress(0, 0, 0, 0, true, "No photos found.")
        }

        val existing = store.indexedIds()
        onProgress(Progress(images.size, 0, 0, 0, false, "Found ${images.size} photos."))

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
                val abort = Progress(
                    images.size, scanned, indexed, skipped, true,
                    "Embedding model not loaded — load EmbeddingGemma 2 first.",
                )
                onProgress(abort)
                return@withContext abort
            }
            store.index(image.record, vector)
            indexed++

            onProgress(
                Progress(images.size, scanned, indexed, skipped, false, "Indexed $indexed / ${images.size}…")
            )
        }

        thumbnails.prune()
        Progress(images.size, scanned, indexed, skipped, true, "Indexed $indexed new photo(s), skipped $skipped.")
            .also(onProgress)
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
        private const val MAX_IMAGES = 2000
        private val PARTIAL = Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED

        val IDLE = Progress(0, 0, 0, 0, done = true, message = "Idle.")
    }
}
