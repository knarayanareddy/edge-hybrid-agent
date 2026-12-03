package com.edgehybrid.agent.tool

import com.edgehybrid.agent.network.SseFrameDecoder
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readUTF8Line
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** An MCP SSE response can remain open after its JSON-RPC result. Do not wait for EOF. */
internal object McpSseResponse {
    suspend fun read(channel: ByteReadChannel, requestId: JsonElement?, json: Json): String {
        val decoder = SseFrameDecoder()
        fun matching(frame: String?): String? {
            if (frame == null) return null
            val parsed = runCatching { json.parseToJsonElement(frame) as? JsonObject }.getOrNull() ?: return null
            if (parsed["id"] != requestId || !(parsed.containsKey("result") || parsed.containsKey("error"))) return null
            return frame
        }
        while (true) {
            val line = channel.readUTF8Line() ?: break
            matching(decoder.accept(line))?.let { return it }
        }
        return matching(decoder.close()) ?: throw McpException("MCP event stream ended without a matching JSON-RPC response")
    }
}
