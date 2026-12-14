package com.edgehybrid.agent.media

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSearchStoreTest {

    private fun store() = MediaSearchStore(InMemoryVectorBackend())

    private fun record(id: String) = MediaRecord(id, label = id, uri = "content://media/$id", dateAdded = 0L)

    @Test
    fun ranksByCosineSimilarity() = runTest {
        val store = store()
        store.index(record("red"), floatArrayOf(1f, 0f, 0f))
        store.index(record("green"), floatArrayOf(0f, 1f, 0f))
        store.index(record("alsoRed"), floatArrayOf(0.9f, 0.1f, 0f))

        val results = store.search(floatArrayOf(1f, 0f, 0f))

        assertEquals(2, results.size)
        assertEquals("red", results[0].record.id)
        assertEquals("alsoRed", results[1].record.id)
    }

    @Test
    fun dropsNonPositiveMatches() = runTest {
        val store = store()
        store.index(record("orthogonal"), floatArrayOf(0f, 1f, 0f))
        store.index(record("opposite"), floatArrayOf(-1f, 0f, 0f))

        assertTrue(store.search(floatArrayOf(1f, 0f, 0f)).isEmpty())
    }

    @Test
    fun leastRecentlyAddedWinsOnDuplicateId() = runTest {
        val store = store()
        store.index(record("dup"), floatArrayOf(0f, 1f, 0f))
        store.index(record("dup"), floatArrayOf(1f, 0f, 0f))

        assertEquals(1, store.count())
        assertEquals("dup", store.search(floatArrayOf(1f, 0f, 0f)).single().record.id)
    }

    @Test
    fun metadataRoundTripsThroughIndex() = runTest {
        val store = store()
        val original = MediaRecord("photo:7", label = "IMG_0007.jpg", uri = "content://media/7", dateAdded = 123L)
        store.index(original, floatArrayOf(1f, 0f, 0f))

        val match = store.search(floatArrayOf(1f, 0f, 0f)).single().record

        assertEquals(original, match)
    }

    @Test
    fun clearEmptiesIndex() = runTest {
        val store = store()
        store.index(record("a"), floatArrayOf(1f, 0f, 0f))
        store.clear()
        assertEquals(0, store.count())
    }

    @Test
    fun indexedIdsReflectStoredRecords() = runTest {
        val store = store()
        store.index(record("a"), floatArrayOf(1f, 0f, 0f))
        store.index(record("b"), floatArrayOf(0f, 1f, 0f))
        assertEquals(setOf("a", "b"), store.indexedIds())
    }
}
