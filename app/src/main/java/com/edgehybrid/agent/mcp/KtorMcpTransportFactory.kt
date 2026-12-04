package com.edgehybrid.agent.mcp

import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Factory providing configured Ktor HTTP clients adhering to MCP protocol version 2025-03-26.
 */
@Singleton
class KtorMcpTransportFactory @Inject constructor() {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val sessionIds = ConcurrentHashMap<String, String>()

    fun updateSessionId(serverId: String, sessionId: String) {
        sessionIds[serverId] = sessionId
    }

    fun getSessionId(serverId: String): String? = sessionIds[serverId]

    fun createClient(config: McpServerConfig): HttpClient {
        return HttpClient(Android) {
            install(ContentNegotiation) {
                json(json)
            }
            install(HttpTimeout) {
                requestTimeoutMillis = 30_000L
                connectTimeoutMillis = 10_000L
                socketTimeoutMillis = 30_000L
            }
            defaultRequest {
                contentType(ContentType.Application.Json)
                header("MCP-Protocol-Version", "2025-03-26")
                val session = sessionIds[config.id]
                if (!session.isNullOrBlank()) {
                    header("Mcp-Session-Id", session)
                }
                if (!config.bearerToken.isNullOrBlank()) {
                    header("Authorization", "Bearer ${config.bearerToken}")
                }
                config.headers.forEach { (k, v) ->
                    header(k, v)
                }
            }
        }
    }
}
