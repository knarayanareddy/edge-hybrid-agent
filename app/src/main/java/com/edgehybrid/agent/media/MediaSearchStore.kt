package com.edgehybrid.agent.media

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** A searchable media item: identity + metadata. The pixels live in [ThumbnailCache], not in RAM. */
data class MediaRecord(
    val id: String,
    val label: String,
    val uri: String,
    val dateAdded: Long,
)

/** A ranked search hit. */
data class MediaMatch(val record: MediaRecord, val score: Float)

/**
 * Media search index over a [VectorBackend].
 *
 * Records are metadata-only; embeddings and metadata are persisted by the backend (a MediaPipe
 * `SqliteVectorStore` on device), so the index survives process death and holds no bitmaps.
 */
@Singleton
class MediaSearchStore @Inject constructor(
    private val backend: VectorBackend,
) {
    private val mutex = Mutex()

    suspend fun index(record: MediaRecord, vector: FloatArray) = withContext(Dispatchers.IO) {
        mutex.withLock { backend.upsert(record.id, vector, record.toMetadata()) }
    }

    suspend fun search(query: FloatArray, k: Int = 24): List<MediaMatch> = withContext(Dispatchers.IO) {
        mutex.withLock {
            backend.search(query, k)
                .map { MediaMatch(it.toMediaRecord(), MediaVectorStore.cosineSimilarity(query, it.embedding)) }
                .filter { it.score > 0f }
                .sortedByDescending { it.score }
                .take(k)
        }
    }

    suspend fun indexedIds(): Set<String> = withContext(Dispatchers.IO) {
        mutex.withLock { backend.allIds() }
    }

    suspend fun count(): Int = indexedIds().size

    suspend fun clear() = withContext(Dispatchers.IO) {
        mutex.withLock { backend.deleteAll() }
    }
}

private fun MediaRecord.toMetadata(): Map<String, String> =
    mapOf(
        KEY_LABEL to label,
        KEY_URI to uri,
        KEY_DATE_ADDED to dateAdded.toString(),
    )

private fun StoredVector.toMediaRecord(): MediaRecord =
    MediaRecord(
        id = id,
        label = metadata[KEY_LABEL] ?: id,
        uri = metadata[KEY_URI].orEmpty(),
        dateAdded = metadata[KEY_DATE_ADDED]?.toLongOrNull() ?: 0L,
    )

private const val KEY_LABEL = "label"
private const val KEY_URI = "uri"
private const val KEY_DATE_ADDED = "date_added"
