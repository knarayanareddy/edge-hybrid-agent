package com.edgehybrid.agent

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.edgehybrid.agent.agent.AgentPolicy
import com.edgehybrid.agent.agent.CloudInferenceEngine
import com.edgehybrid.agent.agent.CloudStreamEvent
import com.edgehybrid.agent.agent.KotlinSuspendDelay
import com.edgehybrid.agent.agent.MonotonicClock
import com.edgehybrid.agent.agent.ProviderSettings
import com.edgehybrid.agent.data.model.ChatMessage
import com.edgehybrid.agent.data.model.ChatRoles
import com.edgehybrid.agent.di.AgentInfrastructureModule
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** The first delta must arrive while the server is deliberately withholding [DONE]. */
@RunWith(AndroidJUnit4::class)
class NetworkStreamingInstrumentedTest {
    @Test fun inferenceDeliversFirstTokenBeforeTheServerCompletes() = runBlocking {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        server.soTimeout = 10_000
        val finish = CountDownLatch(1)
        val worker = thread(isDaemon = true) {
            try {
                server.accept().use { socket ->
                    socket.soTimeout = 10_000
                    val input = BufferedInputStream(socket.getInputStream())
                    fun line(): String {
                        val out = StringBuilder()
                        while (true) {
                            val c = input.read()
                            if (c == -1 || c == '\n'.code) return out.toString().trimEnd('\r')
                            out.append(c.toChar())
                        }
                    }
                    var length = 0
                    var chunked = false
                    line() // request line
                    while (true) {
                        val header = line()
                        if (header.isEmpty()) break
                        if (header.startsWith("Content-Length:", true)) length = header.substringAfter(':').trim().toInt()
                        if (header.startsWith("Transfer-Encoding:", true) && header.contains("chunked", true)) chunked = true
                    }
                    if (chunked) {
                        while (true) {
                            val size = line().substringBefore(';').trim().toInt(16)
                            if (size == 0) { line(); break }
                            repeat(size) { input.read() }
                            line()
                        }
                    } else repeat(length) { input.read() }
                    val out = socket.getOutputStream()
                    out.write("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nTransfer-Encoding: chunked\r\nConnection: close\r\n\r\n".toByteArray())
                    fun chunk(text: String) {
                        val bytes = text.toByteArray(Charsets.UTF_8)
                        out.write("${bytes.size.toString(16)}\r\n".toByteArray())
                        out.write(bytes)
                        out.write("\r\n".toByteArray())
                        out.flush()
                    }
                    chunk("data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"hello\"},\"finish_reason\":null}]}\n\n")
                    finish.await(10, TimeUnit.SECONDS)
                    chunk("data: [DONE]\n\n")
                    out.write("0\r\n\r\n".toByteArray())
                    out.flush()
                }
            } catch (_: Exception) { /* The test assertions report transport failures. */ }
        }
        val json = AgentInfrastructureModule.provideJson()
        val client = AgentInfrastructureModule.provideHttpClient(json)
        try {
            val engine = CloudInferenceEngine(client, json, ProviderSettings("http://127.0.0.1:${server.localPort}/v1", "test-key", "test-model"),
                AgentPolicy(), MonotonicClock(System::nanoTime), KotlinSuspendDelay)
            val first = CompletableDeferred<String>()
            val completion = async(Dispatchers.IO) {
                engine.streamChat(listOf(ChatMessage(role = ChatRoles.USER, content = "hello")), emptyList()).collect { event ->
                    if (event is CloudStreamEvent.AssistantDelta) first.complete(event.text)
                }
            }
            try {
                assertEquals("hello", withTimeout(5_000) { first.await() })
            } finally { finish.countDown() }
            withTimeout(5_000) { completion.await() }
        } finally {
            finish.countDown(); client.close(); server.close(); worker.join(2_000)
        }
    }
}
