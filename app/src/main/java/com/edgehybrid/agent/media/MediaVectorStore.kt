package com.edgehybrid.agent.media

import android.content.Context
import android.util.Log
import com.google.mediapipe.tasks.retrieval.components.SqliteVectorStore
import com.google.mediapipe.tasks.retrieval.model.RetrievalRecord
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** One stored image vector plus its metadata (label / uri / date). */
data class StoredVector(
    val id: String,
    val embedding: FloatArray,
    val metadata: Map<String, String>,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is StoredVector) return false
        return id == other.id && metadata == other.metadata && embedding.contentEquals(other.embedding)
    }

    override fun hashCode(): Int =
        (id.hashCode() * 31 + metadata.hashCode()) * 31 + embedding.contentHashCode()
}

/**
 * Pluggable vector backend. The on-device implementation is a persistent MediaPipe
 * [SqliteVectorStore]; the in-memory implementation backs unit tests and any environment
 * where the SQLite store is unavailable.
 */
interface VectorBackend : AutoCloseable {
    fun upsert(id: String, embedding: FloatArray, metadata: Map<String, String>)
    fun search(query: FloatArray, limit: Int): List<StoredVector>
    fun allIds(): Set<String>
    fun delete(ids: Collection<String>)
    fun deleteAll()
    override fun close()
}

/**
 * Persistent image-vector store backed by MediaPipe's [SqliteVectorStore]
 * (`smart_album_vectors.db` in the app databases dir), mirroring Gallery's Smart Album.
 *
 * Vectors and metadata survive process death — the previous in-memory-only index did not.
 * If the native store cannot be created the class degrades to an in-memory map rather than
 * failing, so the feature still works (without persistence) instead of crashing.
 *
 * Metadata keys are stored with a `_user_` prefix. MediaPipe's `SqliteMemoryStore` merges
 * SQLite column values with parsed user metadata; a user key that collides with a column name
 * (`text`, `embeddings`, `record_id`, …) throws `Multiple entries with same key` on read.
 * Prefixing every user key makes that collision impossible.
 */
@Singleton
class MediaVectorStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : VectorBackend {

    private val lock = Any()

    private val sqlite: SqliteVectorStore? = try {
        SqliteVectorStore(context, DATABASE_NAME, DIMENSION)
    } catch (t: Throwable) {
        Log.w(TAG, "Persistent vector store unavailable; falling back to in-memory index", t)
        null
    }

    private val memory = LinkedHashMap<String, StoredVector>()

    val isPersistent: Boolean get() = sqlite != null

    override fun upsert(id: String, embedding: FloatArray, metadata: Map<String, String>) {
        synchronized(lock) {
            val store = sqlite
            if (store == null) {
                memory[id] = StoredVector(id, embedding, metadata)
                return
            }
            store.upsert(listOf(toRecord(id, embedding, metadata)))
        }
    }

    override fun search(query: FloatArray, limit: Int): List<StoredVector> = synchronized(lock) {
        val store = sqlite
        val records =
            if (store == null) {
                memory.values.toList()
            } else {
                store.search(query, limit).map { it.toStoredVector() }
            }
        records.sortedByDescending { cosineSimilarity(query, it.embedding) }.take(limit)
    }

    override fun allIds(): Set<String> = synchronized(lock) {
        val store = sqlite ?: return@synchronized memory.keys.toSet()
        store.allRecordIds.toSet()
    }

    override fun delete(ids: Collection<String>) {
        if (ids.isEmpty()) return
        synchronized(lock) {
            val store = sqlite
            if (store == null) {
                ids.forEach { memory.remove(it) }
                return
            }
            store.delete(ids.toList())
        }
    }

    override fun deleteAll() {
        synchronized(lock) {
            val store = sqlite
            if (store == null) {
                memory.clear()
                return
            }
            store.deleteAll()
        }
    }

    override fun close() {
        synchronized(lock) {
            memory.clear()
            try {
                sqlite?.close()
            } catch (e: Exception) {
                Log.w(TAG, "Error closing SqliteVectorStore", e)
            }
        }
    }

    private fun toRecord(id: String, embedding: FloatArray, metadata: Map<String, String>) =
        RetrievalRecord(id, emptyList(), embedding, encodeMetadata(metadata))

    private fun RetrievalRecord.toStoredVector(): StoredVector =
        StoredVector(id, embeddings ?: FloatArray(0), decodeMetadata(metadata))

    companion object {
        private const val TAG = "MediaVectorStore"
        const val DATABASE_NAME = "smart_album_vectors.db"
        const val DIMENSION = 768
        private const val USER_PREFIX = "_user_"

        fun encodeMetadata(metadata: Map<String, String>): Map<String, String> =
            metadata.mapKeys { (key, _) -> "$USER_PREFIX$key" }

        fun decodeMetadata(raw: Map<String, String>?): Map<String, String> =
            raw.orEmpty()
                .filterKeys { it.startsWith(USER_PREFIX) }
                .mapKeys { (key, _) -> key.removePrefix(USER_PREFIX) }

        fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
            if (a.size != b.size || a.isEmpty()) return 0f
            var dot = 0f
            var normA = 0f
            var normB = 0f
            for (i in a.indices) {
                dot += a[i] * b[i]
                normA += a[i] * a[i]
                normB += b[i] * b[i]
            }
            val denom = Math.sqrt(normA.toDouble()) * Math.sqrt(normB.toDouble())
            return if (denom > 0.0) (dot / denom).toFloat() else 0f
        }
    }
}

/** In-memory [VectorBackend] for unit tests and non-persistent fallback paths. */
class InMemoryVectorBackend : VectorBackend {
    private val records = LinkedHashMap<String, StoredVector>()

    override fun upsert(id: String, embedding: FloatArray, metadata: Map<String, String>) {
        records[id] = StoredVector(id, embedding, metadata)
    }

    override fun search(query: FloatArray, limit: Int): List<StoredVector> =
        records.values
            .sortedByDescending { MediaVectorStore.cosineSimilarity(query, it.embedding) }
            .take(limit)

    override fun allIds(): Set<String> = records.keys.toSet()

    override fun delete(ids: Collection<String>) = ids.forEach { records.remove(it) }

    override fun deleteAll() = records.clear()

    override fun close() = records.clear()
}
