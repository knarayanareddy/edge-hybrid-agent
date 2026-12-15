package com.edgehybrid.agent.flags

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureFlagsTest {

    @Test
    fun `every roadmap flag defaults to OFF`() {
        val flags = FeatureFlags(InMemoryFlagStore())
        FeatureFlag.entries.forEach { flag ->
            assertFalse("${flag.prefKey} must default to off", flags.isEnabled(flag))
        }
        assertEquals(FeatureFlag.entries.size, flags.snapshot().size)
    }

    @Test
    fun `set and read round-trips through the store`() {
        val store = InMemoryFlagStore()
        val flags = FeatureFlags(store)

        flags.setEnabled(FeatureFlag.LOCAL_INFERENCE, true)
        flags.setEnabled(FeatureFlag.COMPUTER_USE, true)

        assertTrue(flags.isEnabled(FeatureFlag.LOCAL_INFERENCE))
        assertTrue(flags.isEnabled(FeatureFlag.COMPUTER_USE))
        assertFalse(flags.isEnabled(FeatureFlag.HYBRID_ROUTER))

        // A second instance over the same store sees the persisted state.
        val reopened = FeatureFlags(store)
        assertTrue(reopened.isEnabled(FeatureFlag.LOCAL_INFERENCE))
        assertEquals(
            mapOf(
                FeatureFlag.LOCAL_INFERENCE to true,
                FeatureFlag.COMPUTER_USE to true,
            ),
            reopened.snapshot().filterValues { it },
        )
    }

    @Test
    fun `force route defaults to auto and survives invalid values`() {
        val flags = FeatureFlags(InMemoryFlagStore())
        assertEquals(ForceRoute.AUTO, flags.forceRoute)

        flags.forceRoute = ForceRoute.LOCAL
        assertEquals(ForceRoute.LOCAL, flags.forceRoute)

        // Corrupt storage must degrade to AUTO, never throw or pick a route silently.
        val corrupt = FeatureFlags(object : FlagStore by InMemoryFlagStore() {
            override fun getString(key: String, default: String): String = "not-a-route"
        })
        assertEquals(ForceRoute.AUTO, corrupt.forceRoute)
    }

    @Test
    fun `flag lookup by pref key is stable`() {
        assertEquals(FeatureFlag.LOCAL_INFERENCE, FeatureFlag.fromPrefKey("local_inference"))
        assertEquals(FeatureFlag.DOMAIN_PACKS, FeatureFlag.fromPrefKey("domain_packs"))
        assertNull(FeatureFlag.fromPrefKey("does_not_exist"))
        assertEquals("force_route", FeatureFlags.KEY_FORCE_ROUTE)
    }

    @Test
    fun `flag summary lists every flag without secrets`() {
        val flags = FeatureFlags(InMemoryFlagStore())
        flags.setEnabled(FeatureFlag.RAG_MEMORY, true)
        flags.forceRoute = ForceRoute.CLOUD

        val summary = flags.flagSummary()
        FeatureFlag.entries.forEach { assertTrue("missing ${it.prefKey}", summary.contains(it.prefKey)) }
        assertTrue(summary.contains("force_route=cloud"))
        assertTrue(summary.contains("rag_memory=on"))
        assertTrue(summary.contains("local_inference=off"))
    }

    @Test
    fun `each flag declares its owning roadmap phase`() {
        FeatureFlag.entries.forEach { flag ->
            assertTrue(
                "${flag.prefKey} needs a phase",
                flag.phase.matches(Regex("P\\d+")) || flag.phase == "Gallery parity",
            )
            assertTrue("${flag.prefKey} needs a label", flag.label.isNotBlank())
            assertTrue("${flag.prefKey} needs a description", flag.description.isNotBlank())
        }
    }
}
