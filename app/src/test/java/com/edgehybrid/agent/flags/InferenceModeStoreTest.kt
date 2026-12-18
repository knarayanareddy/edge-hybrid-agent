package com.edgehybrid.agent.flags

import org.junit.Assert.assertEquals
import org.junit.Test

class InferenceModeStoreTest {

    @Test
    fun `defaults to cloud and round-trips every mode`() {
        val store = InMemoryFlagStore()
        val modes = InferenceModeStore(store)

        assertEquals(InferenceMode.CLOUD, modes.mode)

        InferenceMode.entries.forEach { mode ->
            modes.mode = mode
            assertEquals(mode, modes.mode)
            // A fresh instance over the same store sees the persisted choice.
            assertEquals(mode, InferenceModeStore(store).mode)
        }
    }

    @Test
    fun `unknown persisted value degrades to cloud`() {
        val store = InMemoryFlagStore()
        store.putString("inference_mode", "bogus")
        assertEquals(InferenceMode.CLOUD, InferenceModeStore(store).mode)
    }
}
