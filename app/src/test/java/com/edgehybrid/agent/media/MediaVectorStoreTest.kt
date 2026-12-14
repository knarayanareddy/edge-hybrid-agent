package com.edgehybrid.agent.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaVectorStoreTest {

    @Test
    fun encodesEveryKeyWithUserPrefix() {
        val encoded = MediaVectorStore.encodeMetadata(mapOf("label" to "IMG_1.jpg", "uri" to "content://1"))
        assertEquals(setOf("_user_label", "_user_uri"), encoded.keys)
        assertEquals("IMG_1.jpg", encoded["_user_label"])
    }

    @Test
    fun decodeStripsPrefixAndDropsForeignKeys() {
        // MediaPipe's store injects its own column names; those must not surface as metadata.
        val decoded = MediaVectorStore.decodeMetadata(
            mapOf(
                "_user_label" to "IMG_1.jpg",
                "_user_uri" to "content://1",
                "text" to "leaked",
                "embeddings" to "[]",
            )
        )
        assertEquals(mapOf("label" to "IMG_1.jpg", "uri" to "content://1"), decoded)
    }

    @Test
    fun decodeOfNullIsEmpty() {
        assertTrue(MediaVectorStore.decodeMetadata(null).isEmpty())
    }

    @Test
    fun cosineSimilarityMatchesGeometry() {
        assertEquals(1f, MediaVectorStore.cosineSimilarity(floatArrayOf(1f, 0f), floatArrayOf(2f, 0f)), 1e-6f)
        assertEquals(0f, MediaVectorStore.cosineSimilarity(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f)), 1e-6f)
        assertEquals(-1f, MediaVectorStore.cosineSimilarity(floatArrayOf(1f, 0f), floatArrayOf(-1f, 0f)), 1e-6f)
    }

    @Test
    fun cosineSimilarityRejectsMismatchedDimensions() {
        assertEquals(0f, MediaVectorStore.cosineSimilarity(floatArrayOf(1f, 0f), floatArrayOf(1f)), 1e-6f)
    }

    @Test
    fun inMemoryBackendRanksBySimilarity() {
        val backend = InMemoryVectorBackend()
        backend.upsert("a", floatArrayOf(1f, 0f, 0f), emptyMap())
        backend.upsert("b", floatArrayOf(0f, 1f, 0f), emptyMap())

        val results = backend.search(floatArrayOf(1f, 0f, 0f), 5)
        assertEquals("a", results.first().id)
        assertEquals(setOf("a", "b"), backend.allIds())
    }
}
