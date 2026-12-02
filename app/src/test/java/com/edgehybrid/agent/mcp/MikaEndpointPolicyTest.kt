package com.edgehybrid.agent.mcp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MikaEndpointPolicyTest {
    @Test fun onlyFixedLocalCompanionUsesCleartext() {
        assertTrue(McpEndpointPolicy.isAllowed(McpEndpointPolicy.MIKA_LOOPBACK))
        assertTrue(McpEndpointPolicy.isAllowed("https://example.org/mcp"))
        listOf("http://localhost:8765/mcp", "http://127.0.0.1:8766/mcp", "http://127.0.0.1:8765/mcp?x=1", "http://192.168.1.5:8765/mcp", "http://127.0.0.1.evil:8765/mcp").forEach {
            assertFalse(it, McpEndpointPolicy.isAllowed(it))
        }
        assertFalse(CuratedMcpServers.MIKA.enabled)
        assertTrue(CuratedMcpServers.MIKA.requiresApiKey)
    }
}
