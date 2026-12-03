package com.edgehybrid.agent.agent

import com.edgehybrid.agent.data.model.ChatMessage
import com.edgehybrid.agent.data.model.ChatRoles
import com.edgehybrid.agent.data.model.ToolDefinition
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudInferenceEngineTest {

    // NOTE: All SSE chunk JSON must be single-line strings.
    // SseFrameDecoder treats every newline as an SSE event boundary —
    // multi-line JSON would be split into broken partial frames.

    @Test
    fun `parses tool call with nested arguments and usage`() = runTest {
        // Three SSE chunks: text delta, complete tool call, finish+usage
        val chunks = listOf(
            """{"id":"c1","choices":[{"index":0,"delta":{"role":"assistant","content":"I'll check that. "},"finish_reason":null}]}""",
            """{"id":"c1","choices":[{"index":0,"delta":{"tool_calls":[{"index":0,"id":"call-weather-tokyo","type":"function","function":{"name":"get_current_weather","arguments":"{\"city\":\"Tokyo\",\"unit\":{\"system\":\"metric\"},\"details\":{\"depth\":{\"days\":3}},\"alerts\":[{\"kind\":\"storm\",\"level\":2}]}"}}]},"finish_reason":null}]}""",
            """{"id":"c1","choices":[{"index":0,"delta":{},"finish_reason":"tool_calls"}],"usage":{"prompt_tokens":41,"completion_tokens":29,"total_tokens":70}}"""
        )

        val client = mockClient(responseBody = sseResponse(chunks))
        val engine = makeEngine(client)

        val events = engine.streamChat(
            messages = listOf(ChatMessage(role = ChatRoles.USER, content = "Weather in Tokyo?")),
            tools = emptyList()
        ).toList()

        val text = events
            .filterIsInstance<CloudStreamEvent.AssistantDelta>()
            .joinToString("") { it.text }

        val turn = events
            .filterIsInstance<CloudStreamEvent.TurnCompleted>()
            .single()
            .turn

        val call = turn.toolCalls.single()

        assertEquals("I'll check that. ", text)
        assertEquals("call-weather-tokyo", call.id)
        assertEquals("get_current_weather", call.function.name)
        assertEquals("Tokyo", call.function.arguments["city"]?.jsonPrimitive?.content)
        assertEquals(
            "metric",
            call.function.arguments["unit"]
                ?.jsonObject?.get("system")?.jsonPrimitive?.content
        )
        assertEquals(
            3,
            call.function.arguments["details"]
                ?.jsonObject?.get("depth")
                ?.jsonObject?.get("days")
                ?.jsonPrimitive?.content?.toInt()
        )
        assertEquals(
            2,
            call.function.arguments["alerts"]
                ?.jsonArray?.first()
                ?.jsonObject?.get("level")
                ?.jsonPrimitive?.content?.toInt()
        )
        assertEquals(41L, turn.usage.promptTokens)
        assertEquals(29L, turn.usage.completionTokens)
        assertTrue(turn.usage.providerReported)
        assertTrue(turn.timeToFirstTokenMs != null)
        assertTrue(turn.generationTimeMs >= turn.timeToFirstTokenMs!!)
    }

    @Test
    fun `retries HTTP 429 and 503 with exponential backoff`() = runTest {
        listOf(HttpStatusCode.TooManyRequests, HttpStatusCode.ServiceUnavailable).forEach { status ->
            val attempts = java.util.concurrent.atomic.AtomicInteger(0)
            val delays = mutableListOf<Long>()

            val client = HttpClient(
                MockEngine {
                    val currentAttempt = attempts.incrementAndGet()
                    if (currentAttempt <= 3) {
                        respond(
                            content = status.description,
                            status = status,
                            headers = headersOf(HttpHeaders.ContentType, "text/plain")
                        )
                    } else {
                        respond(
                            content = sseResponse(listOf(
                                """{"choices":[{"index":0,"delta":{"content":"Recovered"},"finish_reason":"stop"}]}"""
                            )),
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "text/event-stream")
                        )
                    }
                }
            ) {
                expectSuccess = false
                install(ContentNegotiation) { json(testJson) }
            }

            val engine = CloudInferenceEngine(
                httpClient = client,
                json = testJson,
                settings = ProviderSettings(
                    baseUrl = "https://cloud.example/v1",
                    apiKey = null,
                    model = "test-model"
                ),
                policy = AgentPolicy(),
                clock = StepClock(),
                suspendDelay = RecordingDelay(delays)
            )

            val events = engine.streamChat(
                messages = listOf(ChatMessage(role = ChatRoles.USER, content = "Hello")),
                tools = emptyList()
            ).toList()

            assertEquals(4, attempts.get())
            assertEquals(listOf(1_000L, 2_000L, 4_000L), delays)
            assertEquals(
                "Recovered",
                events.filterIsInstance<CloudStreamEvent.AssistantDelta>()
                    .single()
                    .text
            )
        }
    }

    @Test
    fun `rate limits after fallback are bounded`() = runTest {
        val attempts = java.util.concurrent.atomic.AtomicInteger()
        val delays = mutableListOf<Long>()
        val client = HttpClient(MockEngine {
            val status = if (attempts.incrementAndGet() == 1) HttpStatusCode.PaymentRequired else HttpStatusCode.ServiceUnavailable
            respond("unavailable", status, headersOf(HttpHeaders.ContentType, "text/plain"))
        }) {
            expectSuccess = false
            install(ContentNegotiation) { json(testJson) }
        }
        val engine = CloudInferenceEngine(client, testJson,
            ProviderSettings("https://cloud.example/v1", null, "paid-model"),
            AgentPolicy(), StepClock(), RecordingDelay(delays))
        val failure = runCatching {
            engine.streamChat(listOf(ChatMessage(role = ChatRoles.USER, content = "Hello")), emptyList()).toList()
        }.exceptionOrNull()
        assertTrue(failure is ProviderHttpException)
        assertEquals(5, attempts.get()) // one fallback plus four attempts
        assertEquals(listOf(1000L, 2000L, 4000L), delays)
        client.close()
    }

    @Test
    fun `long retry after is reported without waiting or retrying early`() = runTest {
        val attempts = java.util.concurrent.atomic.AtomicInteger()
        val delays = mutableListOf<Long>()
        val client = HttpClient(MockEngine {
            attempts.incrementAndGet()
            respond("rate limited", HttpStatusCode.TooManyRequests,
                headersOf(HttpHeaders.RetryAfter, "600"))
        }) {
            expectSuccess = false
            install(ContentNegotiation) { json(testJson) }
        }
        val engine = CloudInferenceEngine(client, testJson,
            ProviderSettings("https://cloud.example/v1", null, "test-model"),
            AgentPolicy(), StepClock(), RecordingDelay(delays))
        val failure = runCatching {
            engine.streamChat(listOf(ChatMessage(role = ChatRoles.USER, content = "Hello")), emptyList()).toList()
        }.exceptionOrNull()
        assertTrue(failure is ProviderHttpException)
        assertEquals(1, attempts.get())
        assertTrue(delays.isEmpty())
        client.close()
    }

    @Test
    fun `recovers from HTTP 402 by falling back to free model`() = runTest {
        val attempts = java.util.concurrent.atomic.AtomicInteger(0)
        val modelsRequested = mutableListOf<String>()

        val client = HttpClient(
            MockEngine { request ->
                val bodyText = (request.body as? io.ktor.http.content.OutgoingContent.ByteArrayContent)
                    ?.bytes()?.let { String(it) } ?: ""
                val modelName = runCatching {
                    testJson.parseToJsonElement(bodyText).jsonObject["model"]?.jsonPrimitive?.content
                }.getOrNull().orEmpty()
                modelsRequested.add(modelName)

                val current = attempts.incrementAndGet()
                if (current == 1) {
                    respond(
                        content = """{"error":{"message":"User has insufficient credits","code":402}}""",
                        status = HttpStatusCode.PaymentRequired,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                } else {
                    respond(
                        content = sseResponse(listOf(
                            """{"choices":[{"index":0,"delta":{"content":"Free model response"},"finish_reason":"stop"}]}"""
                        )),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "text/event-stream")
                    )
                }
            }
        ) {
            expectSuccess = false
            install(ContentNegotiation) { json(testJson) }
        }

        val engine = CloudInferenceEngine(
            httpClient = client,
            json = testJson,
            settings = ProviderSettings(
                baseUrl = "https://cloud.example/v1",
                apiKey = "test-key",
                model = "google/gemini-3.8-flash"
            ),
            policy = AgentPolicy(),
            clock = StepClock(),
            suspendDelay = RecordingDelay()
        )

        val events = engine.streamChat(
            messages = listOf(ChatMessage(role = ChatRoles.USER, content = "Hello")),
            tools = emptyList()
        ).toList()

        assertEquals(2, attempts.get())
        assertEquals("google/gemini-3.8-flash", modelsRequested[0])
        assertEquals(CloudInferenceEngine.FREE_FALLBACK_MODEL, modelsRequested[1])
        assertEquals(
            "Free model response",
            events.filterIsInstance<CloudStreamEvent.AssistantDelta>().single().text
        )
    }

    @Test
    fun `Google AI Studio normalizes model name by stripping google prefix`() = runTest {
        var requestedModel = ""

        val client = HttpClient(
            MockEngine { request ->
                val bodyText = (request.body as? io.ktor.http.content.OutgoingContent.ByteArrayContent)
                    ?.bytes()?.let { String(it) } ?: ""
                requestedModel = runCatching {
                    testJson.parseToJsonElement(bodyText).jsonObject["model"]?.jsonPrimitive?.content
                }.getOrNull().orEmpty()

                respond(
                    content = sseResponse(listOf(
                        """{"choices":[{"index":0,"delta":{"content":"Response from Gemini 3.8 Flash"},"finish_reason":"stop"}]}"""
                    )),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/event-stream")
                )
            }
        ) {
            expectSuccess = false
            install(ContentNegotiation) { json(testJson) }
        }

        val engine = CloudInferenceEngine(
            httpClient = client,
            json = testJson,
            settings = ProviderSettings(
                baseUrl = com.edgehybrid.agent.data.local.SecureKeyStore.DEFAULT_GOOGLE_AI_STUDIO_ENDPOINT,
                apiKey = "AIzaFakeKey",
                model = "google/gemini-3.8-flash"
            ),
            policy = AgentPolicy(),
            clock = StepClock(),
            suspendDelay = RecordingDelay()
        )

        val events = engine.streamChat(
            messages = listOf(ChatMessage(role = ChatRoles.USER, content = "Hello")),
            tools = emptyList()
        ).toList()

        assertEquals("gemini-3.8-flash", requestedModel)
        assertEquals(
            "Response from Gemini 3.8 Flash",
            events.filterIsInstance<CloudStreamEvent.AssistantDelta>().single().text
        )
    }

    @Test
    fun `Google AI Studio failure falls over to OpenRouter free tier`() = runTest {
        val attempts = java.util.concurrent.atomic.AtomicInteger(0)
        val requestedModels = mutableListOf<String>()

        val client = HttpClient(
            MockEngine { request ->
                val bodyText = (request.body as? io.ktor.http.content.OutgoingContent.ByteArrayContent)
                    ?.bytes()?.let { String(it) } ?: ""
                val model = runCatching {
                    testJson.parseToJsonElement(bodyText).jsonObject["model"]?.jsonPrimitive?.content
                }.getOrNull().orEmpty()
                requestedModels.add(model)

                val attempt = attempts.incrementAndGet()
                if (attempt == 1) {
                    respond(
                        content = """{"error":{"message":"API_KEY_INVALID","code":400}}""",
                        status = HttpStatusCode.BadRequest,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                } else {
                    respond(
                        content = sseResponse(listOf(
                            """{"choices":[{"index":0,"delta":{"content":"Fallback success"},"finish_reason":"stop"}]}"""
                        )),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "text/event-stream")
                    )
                }
            }
        ) {
            expectSuccess = false
            install(ContentNegotiation) { json(testJson) }
        }

        val engine = CloudInferenceEngine(
            httpClient = client,
            json = testJson,
            settings = ProviderSettings(
                baseUrl = com.edgehybrid.agent.data.local.SecureKeyStore.DEFAULT_GOOGLE_AI_STUDIO_ENDPOINT,
                apiKey = "AIzaBadKey",
                model = "google/gemini-3.8-flash"
            ),
            policy = AgentPolicy(),
            clock = StepClock(),
            suspendDelay = RecordingDelay()
        )

        val events = engine.streamChat(
            messages = listOf(ChatMessage(role = ChatRoles.USER, content = "Hello")),
            tools = emptyList()
        ).toList()

        assertEquals(2, attempts.get())
        assertEquals("gemini-3.8-flash", requestedModels[0])
        assertEquals(CloudInferenceEngine.FREE_FALLBACK_MODEL, requestedModels[1])
        assertEquals(
            "Fallback success",
            events.filterIsInstance<CloudStreamEvent.AssistantDelta>().single().text
        )
    }

    // --- Helpers ---



    private fun makeEngine(client: HttpClient): CloudInferenceEngine =
        CloudInferenceEngine(
            httpClient = client,
            json = testJson,
            settings = ProviderSettings(
                baseUrl = "https://cloud.example/v1",
                apiKey = "test-key",
                model = "test-model"
            ),
            policy = AgentPolicy(),
            clock = StepClock(),
            suspendDelay = RecordingDelay()
        )

    private fun mockClient(responseBody: String): HttpClient =
        HttpClient(
            MockEngine {
                respond(
                    content = responseBody,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/event-stream")
                )
            }
        ) {
            expectSuccess = false
            install(ContentNegotiation) { json(testJson) }
        }

    /** Each chunk becomes a single `data: <json>` line, terminated by [DONE]. */
    private fun sseResponse(chunks: List<String>): String =
        chunks.joinToString(separator = "\n\n") { chunk -> "data: $chunk" } +
            "\n\ndata: [DONE]\n\n"

    private class StepClock : MonotonicClock {
        private var now = 0L
        override fun nowNanos(): Long = now.also { now += 1_000_000L }
    }

    private class RecordingDelay(
        private val delays: MutableList<Long> = mutableListOf()
    ) : SuspendDelay {
        override suspend fun wait(delayMs: Long) { delays += delayMs }
    }

    companion object {
        private val testJson = kotlinx.serialization.json.Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true
        }
    }
}