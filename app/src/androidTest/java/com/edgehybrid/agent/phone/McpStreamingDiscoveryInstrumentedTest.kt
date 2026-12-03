package com.edgehybrid.agent.phone

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.edgehybrid.agent.data.local.SecureKeyStore
import com.edgehybrid.agent.di.AgentInfrastructureModule
import com.edgehybrid.agent.mcp.McpEndpointPolicy
import com.edgehybrid.agent.tool.McpSettings
import com.edgehybrid.agent.tool.StreamableHttpMcpClient
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Real HTTP: discovery returns while the MCP server keeps its event stream open. */
@RunWith(AndroidJUnit4::class)
class McpStreamingDiscoveryInstrumentedTest {
    @Test fun listToolsDoesNotWaitForPersistentSseConnectionToClose() = runBlocking {
        val server = ServerSocket(8765, 5, InetAddress.getByName("127.0.0.1"))
        server.soTimeout = 15_000
        val finish = CountDownLatch(1)
        val worker = thread(isDaemon = true) {
            try {
                repeat(3) {
                    server.accept().use { socket ->
                        socket.soTimeout = 10_000
                        val input = BufferedInputStream(socket.getInputStream())
                        fun line(): String {
                            val result = StringBuilder()
                            while (true) {
                                val c = input.read()
                                if (c == -1 || c == '\n'.code) return result.toString().trimEnd('\r')
                                result.append(c.toChar())
                            }
                        }
                        line()
                        var length = 0
                        var chunked = false
                        while (true) {
                            val header = line()
                            if (header.isEmpty()) break
                            if (header.startsWith("Content-Length:", true)) length = header.substringAfter(':').trim().toInt()
                            if (header.startsWith("Transfer-Encoding:", true) && header.contains("chunked", true)) chunked = true
                        }
                        val body = java.io.ByteArrayOutputStream()
                        if (chunked) {
                            while (true) {
                                val size = line().substringBefore(';').trim().toInt(16)
                                if (size == 0) { line(); break }
                                repeat(size) { body.write(input.read()) }
                                line()
                            }
                        } else repeat(length) { body.write(input.read()) }
                        val request = Json.parseToJsonElement(body.toString("UTF-8")).jsonObject
                        val method = request["method"]!!.jsonPrimitive.content
                        val out = socket.getOutputStream()
                        if (method == "notifications/initialized") {
                            out.write("HTTP/1.1 202 Accepted\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                        } else if (method == "initialize") {
                            val result = "{\"jsonrpc\":\"2.0\",\"id\":${request["id"]},\"result\":{}}"
                            out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${result.toByteArray().size}\r\nConnection: close\r\n\r\n" + result).toByteArray())
                        } else {
                            val event = "data: {\"jsonrpc\":\"2.0\",\"id\":${request["id"]},\"result\":{\"tools\":[{\"name\":\"example_tool\",\"inputSchema\":{\"type\":\"object\"}}]}}\n\n"
                            out.write("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nTransfer-Encoding: chunked\r\nConnection: close\r\n\r\n".toByteArray())
                            out.write("${event.toByteArray().size.toString(16)}\r\n".toByteArray())
                            out.write(event.toByteArray()); out.write("\r\n".toByteArray()); out.flush()
                            finish.await(10, TimeUnit.SECONDS)
                        }
                        out.flush()
                    }
                }
            } catch (_: Exception) { /* The test assertions report transport failures. */ }
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        val json = AgentInfrastructureModule.provideJson()
        val http = AgentInfrastructureModule.provideHttpClient(json)
        try {
            val mcp = StreamableHttpMcpClient(http, json, McpSettings(true, McpEndpointPolicy.MIKA_LOOPBACK, null), SecureKeyStore(context))
            val discovery = async(Dispatchers.IO) { mcp.listTools() }
            try {
                assertEquals("example_tool", withTimeout(5_000) { discovery.await() }.single().function.name)
            } finally { finish.countDown() }
        } finally { finish.countDown(); http.close(); server.close(); worker.join(2_000) }
    }
}
