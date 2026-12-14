package com.edgehybrid.agent.media

import android.graphics.Bitmap
import com.edgehybrid.agent.rag.VectorEmbedding
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

data class IndexedMedia(
    val id: String,
    val label: String,
    val bitmap: Bitmap? = null,
    val vector: FloatArray,
) {
    fun similarity(query: FloatArray): Float =
        VectorEmbedding(id, label, vector).cosineSimilarity(query)
}

/** In-memory media index with cosine ranking (Gallery Smart Album thin slice). */
@Singleton
class MediaSearchStore @Inject constructor() {
    private val mutex = Mutex()
    private val items = LinkedHashMap<String, IndexedMedia>()

    suspend fun add(item: IndexedMedia) = mutex.withLock { items[item.id] = item }

    suspend fun search(query: FloatArray, k: Int = 6): List<Pair<IndexedMedia, Float>> =
        mutex.withLock {
            items.values.map { it to it.similarity(query) }
                .filter { it.second > 0f }
                .sortedByDescending { it.second }
                .take(k)
        }

    suspend fun size(): Int = mutex.withLock { items.size }

    suspend fun clear() = mutex.withLock { items.clear() }
}
