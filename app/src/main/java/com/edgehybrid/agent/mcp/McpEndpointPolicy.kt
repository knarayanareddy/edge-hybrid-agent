package com.edgehybrid.agent.mcp

/** Only the pinned Mika companion endpoint may use cleartext; custom servers remain HTTPS. */
object McpEndpointPolicy {
    const val MIKA_LOOPBACK = "http://127.0.0.1:8765/mcp"
    fun isAllowed(url: String): Boolean = url == MIKA_LOOPBACK || url.startsWith("https://")
}
