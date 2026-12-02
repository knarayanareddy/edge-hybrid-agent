package com.edgehybrid.agent.tool

import com.edgehybrid.agent.agent.ConfirmationGate
import com.edgehybrid.agent.agent.ToolConfirmationPolicy
import com.edgehybrid.agent.agent.NoJev
import com.edgehybrid.agent.jev.JevSafetyGate
import com.edgehybrid.agent.nativeactions.ActionConfirmationRegistry
import com.edgehybrid.agent.data.model.FunctionDefinition
import com.edgehybrid.agent.data.model.ModelToolCall
import com.edgehybrid.agent.data.model.ToolCallFunction
import com.edgehybrid.agent.data.model.ToolDefinition
import com.edgehybrid.agent.mcp.CuratedMcpServers
import com.edgehybrid.agent.mcp.McpEndpointPolicy
import com.edgehybrid.agent.mcp.McpServerSource
import com.edgehybrid.agent.mcp.McpTokenSource
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MikaCompanionRoutingTest {
    @Test fun discoveryAndTaskCallsRouteThroughTheEnabledMcpServer() = runTest {
        var enabled = true
        val calls = mutableListOf<String>()
        var endpoint = ""
        var token: String? = null
        val definition = ToolDefinition(function = FunctionDefinition(
            "mika_run_task", "Delegate to Mika", buildJsonObject { put("type", "object") }
        ))
        val client = object : McpClient, OverridableMcpClient {
            override fun withOverride(endpoint: String, token: String?): Boolean {
                if (!McpEndpointPolicy.isAllowed(endpoint)) return false
                thisEndpoint(endpoint)
                thisToken(token)
                return true
            }
            private fun thisEndpoint(value: String) { endpoint = value }
            private fun thisToken(value: String?) { token = value }
            override suspend fun listTools() = listOf(definition)
            override suspend fun callTool(call: ModelToolCall): McpCallResult {
                calls += call.function.name
                return McpCallResult("{\"task_id\":\"task-1\"}", false)
            }
        }
        val source = object : McpServerSource {
            override fun enabledServers() = if (enabled) listOf(CuratedMcpServers.MIKA.copy(enabled = true)) else emptyList()
            override fun tokenFor(serverId: String) = "test-token"
        }
        val router = McpMultiServerRouter(source, McpTokenSource { null }, client)
        assertEquals(listOf(definition), router.discoverToolsByServer()["mika"])
        val call = ModelToolCall("call-1", function = ToolCallFunction("mika_run_task", buildJsonObject { put("goal", "test") }))
        val loader = object : SkillLoader {
            override suspend fun listTools() = emptyList<ToolDefinition>()
            override suspend fun execute(call: ModelToolCall): ToolExecutionOutcome = error("unexpected local tool")
        }
        val gateway = ToolGateway(loader, router, client, NoJev)
        val catalog = gateway.loadCatalog()
        assertTrue("Mika should be routed as remote", "mika_run_task" in catalog.remoteToolNames)
        val registry = ActionConfirmationRegistry()
        val gate = ConfirmationGate(ToolConfirmationPolicy(), registry, loader, gateway, JevSafetyGate(NoJev))
        val pending = gate.gate(call, isRemote = true) as ConfirmationGate.GateResult.NeedsApproval
        assertTrue("no task before approval", calls.isEmpty())
        val approved = gate.runApproved(call, pending.confirmation.id) as ConfirmationGate.GateResult.Approved
        val result = approved.execute()
        assertTrue(result.contains("task-1"))
        assertEquals(McpEndpointPolicy.MIKA_LOOPBACK, endpoint)
        assertEquals("test-token", token)
        assertEquals(listOf("mika_run_task"), calls)
        enabled = false
        assertTrue(router.discoverToolsByServer().isEmpty())
        assertEquals(null, router.callOn("mika", call))
        assertEquals(1, calls.size)
    }
}
