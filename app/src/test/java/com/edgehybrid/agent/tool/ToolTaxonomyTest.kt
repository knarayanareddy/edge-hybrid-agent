package com.edgehybrid.agent.tool

import com.edgehybrid.agent.agent.ToolConfirmationPolicy
import com.edgehybrid.agent.nativeactions.ActionRiskTier
import com.edgehybrid.agent.nativeactions.NativeTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolTaxonomyTest {

    private val policy = ToolConfirmationPolicy()

    @Test
    fun `every native tool and bundled skill is tagged`() {
        val names = ToolTaxonomy.all.map { it.name }.toSet()
        NativeTool.entries.forEach { tool ->
            assertTrue("missing native tool ${tool.toolName}", tool.toolName in names)
        }
        listOf("skill:calculator.js", "skill:device_info.js", "skill:web_extract.js").forEach {
            assertTrue("missing bundled skill $it", it in names)
        }
    }

    @Test
    fun `no tool is tagged twice`() {
        val names = ToolTaxonomy.all.map { it.name }
        assertEquals(names.size, names.toSet().size)
    }

    @Test
    fun `tiers always come from the security policy`() {
        ToolTaxonomy.all.forEach { entry ->
            assertEquals(
                "${entry.name} tier drifted from ToolConfirmationPolicy",
                policy.tierFor(entry.name),
                entry.confirmationTier,
            )
        }
    }

    @Test
    fun `tier0 is a bounded offline set of simple tools`() {
        val tier0 = ToolTaxonomy.tier0()
        assertTrue("tier0 too small: ${tier0.size}", tier0.size in 15..25)
        tier0.forEach { entry ->
            assertTrue("${entry.name} needs a network call", entry.offlineCapable)
            assertTrue(
                "${entry.name} has complex arguments",
                entry.argumentComplexity.ordinal <= ArgumentComplexity.MODERATE.ordinal,
            )
            assertFalse(
                "${entry.name} must never be proposed by Tier-0",
                entry.confirmationTier == ActionRiskTier.CONFIRM_STRICT,
            )
            assertNotNull("${entry.name} is not in the catalog", ToolTaxonomy.byName(entry.name))
        }
    }

    @Test
    fun `network and credential tools are excluded from tier0`() {
        val tier0Names = ToolTaxonomy.tier0Names
        listOf(
            "get_current_weather",
            "search_wikipedia",
            "convert_currency",
            "live_web_search",
            "extract_webpage_content",
            "send_telegram_message",
            "send_sms",
            "register_mcp_server",
            "read_clipboard",
            "create_custom_tool",
            "skill:web_extract.js",
        ).forEach { assertFalse("$it leaked into tier0", it in tier0Names) }
    }

    @Test
    fun `network flags match the implementation`() {
        // These fetch from httpClient. A wrong "offline" tag would let a tiny model
        // promise an airplane-mode answer it cannot produce.
        listOf(
            "get_current_weather",
            "search_wikipedia",
            "convert_currency",
            "live_web_search",
            "extract_webpage_content",
            "send_telegram_message",
            "skill:web_extract.js",
        ).forEach { name ->
            assertFalse("$name is network-bound", ToolTaxonomy.byName(name)!!.offlineCapable)
        }
        // plan_transit_journey renders hardcoded data plus a maps URL; no fetch.
        assertTrue(ToolTaxonomy.byName("plan_transit_journey")!!.offlineCapable)
    }
}
