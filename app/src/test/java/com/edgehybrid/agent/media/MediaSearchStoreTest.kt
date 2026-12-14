package com.edgehybrid.agent.media

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSearchStoreTest {

    private fun item(id: String, vector: FloatArray) =
        IndexedMedia(id = id, label = id, bitmap = null, vector = vector)

    @Test
    fun ranksByCosineSimilarity() = runTest {
        val store = MediaSearchStore()
        store.add(item("red", floatArrayOf(1f, 0f, 0f)))
        store.add(item("green", floatArrayOf(0f, 1f, 0f)))
        store.add(item("alsoRed", floatArrayOf(0.9f, 0.1f, 0f)))

        val results = store.search(floatArrayOf(1f, 0f, 0f))

        assertEquals(2, results.size)
        assertEquals("red", results[0].first.id)
        assertEquals("alsoRed", results[1].first.id)
    }

    @Test
    fun dropsNonPositiveMatches() = runTest {
        val store = MediaSearchStore()
        store.add(item("orthogonal", floatArrayOf(0f, 1f, 0f)))
        store.add(item("opposite", floatArrayOf(-1f, 0f, 0f)))

        val results = store.search(floatArrayOf(1f, 0f, 0f))

        assertTrue(results.isEmpty())
    }

    @Test
    fun leastRecentlyAddedWinsOnDuplicateId() = runTest {
        val store = MediaSearchStore()
        store.add(item("dup", floatArrayOf(0f, 1f, 0f)))
        store.add(item("dup", floatArrayOf(1f, 0f, 0f)))

        assertEquals(1, store.size())
        val results = store.search(floatArrayOf(1f, 0f, 0f))
        assertEquals("dup", results.single().first.id)
    }

    @Test
    fun clearEmptiesIndex() = runTest {
        val store = MediaSearchStore()
        store.add(item("a", floatArrayOf(1f, 0f, 0f)))
        store.clear()
        assertEquals(0, store.size())
    }
}
