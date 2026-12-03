package com.edgehybrid.agent.tool

import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class McpSseResponseTest {
    @Test fun returnsMatchingResultWithoutWaitingForStreamClosure() = runTest {
        val channel = ByteChannel(autoFlush = true)
        val task = async { McpSseResponse.read(channel, JsonPrimitive(7), Json) }
        val frames = ": heartbeat\n\ndata: {\"method\":\"notifications/progress\"}\n\n" +
            "data: {\"jsonrpc\":\"2.0\",\"id\":6,\"result\":{}}\n\n" +
            "data: {\"jsonrpc\":\"2.0\",\"id\":7,\"result\":{\"tools\":[]}}\n\n"
        channel.writeFully(frames.toByteArray())
        assertEquals("{\"jsonrpc\":\"2.0\",\"id\":7,\"result\":{\"tools\":[]}}", withTimeout(1000) { task.await() })
        assertTrue(!channel.isClosedForRead)
        channel.close(null)
    }

    @Test fun eofWithoutMatchingResponseIsError() = runTest {
        val channel = ByteChannel(autoFlush = true)
        channel.writeFully("data: {\"id\":2,\"result\":{}}\n\n".toByteArray())
        channel.close(null)
        val error = runCatching { McpSseResponse.read(channel, JsonPrimitive(1), Json) }.exceptionOrNull()
        assertTrue(error is McpException)
    }
}
