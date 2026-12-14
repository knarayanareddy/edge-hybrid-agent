package com.edgehybrid.agent.agent

import com.edgehybrid.agent.data.model.ChatMessage
import com.edgehybrid.agent.data.model.ChatRoles
import com.edgehybrid.agent.data.model.FunctionDefinition
import com.edgehybrid.agent.data.model.ToolDefinition
import com.google.ai.edge.litertlm.Message
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** These exercise the LiteRT boundary without loading any native library. */
class LiteRtMappingTest {

    @Test
    fun `roles map to lite rt roles`() {
        assertEquals(Message.Companion.system("s").role, ChatMessage(ChatRoles.SYSTEM, "s").toLiteRtMessage().role)
        assertEquals(Message.Companion.user("u").role, ChatMessage(ChatRoles.USER, "u").toLiteRtMessage().role)
        assertEquals(Message.Companion.model("a").role, ChatMessage(ChatRoles.ASSISTANT, "a").toLiteRtMessage().role)
        assertEquals(Message.Companion.tool(com.google.ai.edge.litertlm.Contents.of("t")).role,
            ChatMessage(ChatRoles.TOOL, "t", name = "set_timer").toLiteRtMessage().role)
    }

    @Test
    fun `tool response carries the tool name and payload`() {
        val mapped = ChatMessage(ChatRoles.TOOL, "{\"ok\":true}", name = "set_timer")
            .toLiteRtMessage()
        val responses = mapped.contents.contents
            .filterIsInstance<com.google.ai.edge.litertlm.Content.ToolResponse>()
        assertEquals("set_timer", responses.single().name)
        assertTrue(responses.single().response.toString().contains("\"ok\":true"))
    }

    @Test
    fun `tool definition serializes to its schema`() {
        val definition = ToolDefinition(
            function = FunctionDefinition(
                name = "set_timer",
                description = "Set a timer",
                parameters = buildJsonObject { put("type", "object") },
            )
        )
        val schema = definition.toOpenApiTool(Json).getToolDescriptionJsonString()
        assertTrue(schema.contains("set_timer"))
        assertTrue(schema.contains("Set a timer"))
    }

    @Test
    fun `open api tool never executes locally`() {
        val definition = ToolDefinition(
            function = FunctionDefinition("set_timer", "Set a timer", buildJsonObject {})
        )
        val result = definition.toOpenApiTool(Json).execute("{}")
        assertTrue(result.contains("AgentOrchestrator only"))
    }

    @Test
    fun `tool calls become app model tool calls`() {
        val call = com.google.ai.edge.litertlm.ToolCall(
            "set_timer",
            mapOf("seconds" to 60.0),
        )
        val mapped = call.toModelToolCall(index = 0)
        assertEquals("set_timer", mapped.function.name)
        assertEquals(60.0, mapped.function.arguments["seconds"].toString().toDouble(), 0.0)
        assertTrue(mapped.id.startsWith("local-"))
    }

    @Test
    fun `stream text reads text content only`() {
        val message = Message.user("hello")
        assertEquals("hello", message.streamText())
    }
}
