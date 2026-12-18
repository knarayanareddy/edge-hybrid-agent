package com.edgehybrid.agent.agent

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import com.edgehybrid.agent.data.model.ChatMessage
import com.edgehybrid.agent.data.model.ChatRoles
import com.edgehybrid.agent.data.model.ModelToolCall
import com.edgehybrid.agent.data.model.ToolCallFunction
import com.edgehybrid.agent.data.model.ToolDefinition
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.OpenApiTool
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.tool
import com.google.gson.Gson
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** Pure mapping helpers — unit-testable with no native libraries loaded. */
internal fun ChatMessage.toLiteRtMessage(): Message = when (role) {
    ChatRoles.SYSTEM -> Message.system(content.orEmpty())
    ChatRoles.USER -> Message.user(content.orEmpty())
    ChatRoles.ASSISTANT -> Message.model(content.orEmpty())
    ChatRoles.TOOL -> Message.tool(
        Contents.of(Content.ToolResponse(name ?: "unknown_tool", content.orEmpty()))
    )
    else -> Message.user(content.orEmpty())
}

internal fun ToolDefinition.toOpenApiTool(json: Json): OpenApiTool = object : OpenApiTool {
    // LiteRT's OpenApiTool adapter expects the bare function object, not the
    // {"type":"function","function":{...}} envelope used by the cloud API.
    override fun getToolDescriptionJsonString(): String =
        json.encodeToString(this@toOpenApiTool.function)

    /** Never called: automaticToolCalling is false, so the host stays the only executor. */
    override fun execute(arguments: String): String =
        """{"error":"Local model tools are executed by AgentOrchestrator only."}"""
}

internal fun com.google.ai.edge.litertlm.ToolCall.toModelToolCall(index: Int): ModelToolCall {
    val argsJson = Gson().toJsonTree(arguments).toString()
    return ModelToolCall(
        id = "local-${UUID.randomUUID()}-$index",
        function = ToolCallFunction(name, Json.parseToJsonElement(argsJson).jsonObject)
    )
}

internal fun Message.streamText(): String =
    contents.contents.filterIsInstance<Content.Text>().joinToString { it.text }

/**
 * Local inference engine backed by LiteRT-LM (roadmap P1, flag `local_inference`).
 *
 * `automaticToolCalling = false` is deliberate: a local tool call is converted into the
 * same `ModelToolCall` the cloud path emits, and ConfirmationGate remains the sole
 * executor. No provider key or network is involved.
 */
@Singleton
class LocalLiteRtEngine @Inject constructor(
    private val json: Json,
    @ApplicationContext private val context: Context
) : InferenceEngine {

    private val engineMutex = Mutex()
    private var activeEngine: Engine? = null
    private var activeModelPath: String? = null
    private val backendCache = mutableMapOf<String, Backend>()

    override fun streamChat(
        messages: List<ChatMessage>,
        tools: List<ToolDefinition>
    ): Flow<CloudStreamEvent> = flow {
        val modelPath = activeModelPath
            ?: throw IllegalStateException("No local model is active. Download one in Settings.")
        val engine = activeEngine
            ?: throw IllegalStateException("Local engine is not initialized.")

        val systemMessage = messages.firstOrNull { it.role == ChatRoles.SYSTEM }
        val history = messages.filter { it.role != ChatRoles.SYSTEM }
            .dropLast(1)
            .map { it.copy(content = it.content?.take(LOCAL_HISTORY_CHARS)).toLiteRtMessage() }
        val last = messages.lastOrNull()
            ?: throw IllegalArgumentException("Cannot stream an empty conversation")

        // The cloud system prompt (persona + skills + memory + 79 tool schemas) is
        // ~8.5k tokens here. A tiny local context must get a bounded version; the
        // full prompt stays on the cloud path.
        val config = ConversationConfig(
            systemInstruction = systemMessage?.content
                ?.take(LOCAL_SYSTEM_PROMPT_CHARS)
                ?.let(Contents::of) ?: Contents.of(""),
            initialMessages = history,
            tools = tools.take(MAX_LOCAL_TOOLS).map { tool(it.toOpenApiTool(json)) },
            // Gallery sets samplerConfig = null on NPU; the delegate owns sampling.
            samplerConfig = if (backendCache[modelPath] is Backend.NPU) {
                null
            } else {
                SamplerConfig(DEFAULT_TOP_K, DEFAULT_TOP_P, DEFAULT_TEMPERATURE, 0)
            },
            automaticToolCalling = false,
        )

        val conversation = engine.createConversation(config)
        val startedAt = System.nanoTime()
        var firstTokenAt: Long? = null
        val text = StringBuilder()
        val calls = mutableListOf<ModelToolCall>()
        try {
            conversation.sendMessageAsync(last.toLiteRtMessage()).collect { message ->
                val delta = message.streamText()
                if (delta.isNotEmpty()) {
                    if (firstTokenAt == null) firstTokenAt = System.nanoTime()
                    val previous = text.length
                    text.append(delta)
                    emit(CloudStreamEvent.AssistantDelta(text.substring(previous)))
                }
                message.toolCalls.forEachIndexed { index, call ->
                    calls += call.toModelToolCall(index + calls.size)
                }
            }

            emit(
                CloudStreamEvent.TurnCompleted(
                    ModelTurn(
                        content = text.toString(),
                        toolCalls = calls,
                        finishReason = if (calls.isEmpty()) "stop" else "tool_calls",
                        usage = TokenUsage(0, 0, false),
                        timeToFirstTokenMs = firstTokenAt?.let {
                            TimeUnit.NANOSECONDS.toMillis(it - startedAt)
                        },
                        generationTimeMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)
                    )
                )
            )
        } finally {
            conversation.cancelProcess()
            conversation.close()
        }
    }

    /** Loads a model with an NPU → GPU → CPU fallback and real exception logging. */
    suspend fun load(modelPath: String, preferNpu: Boolean = false) = withContext(Dispatchers.Default) {
        engineMutex.withLock {
            activeEngine?.close()
            activeEngine = null
            activeModelPath = null

            // Gallery passes the app's native library dir so the NPU delegate can
            // find its vendor .so files; the no-arg form is not enough on One UI.
            val nativeLibDir = context.applicationInfo.nativeLibraryDir
            // Gallery's allowlist runs Gemma 4 E2B on GPU (accelerators "gpu,cpu").
            // NPU is opt-in only for models that actually carry an NPU delegate.
            val attempts = buildList {
                if (preferNpu) add(Backend.NPU(nativeLibraryDir = nativeLibDir))
                add(Backend.GPU())
                add(Backend.CPU())
            }
            val multimodal = modelPath.contains("gemma4", ignoreCase = true) ||
                modelPath.contains("gemma-4", ignoreCase = true)
            val failures = mutableListOf<String>()
            for (backend in attempts) {
                try {
                    val config = EngineConfig(
                        modelPath = modelPath,
                        backend = backend,
                        // Gemma 4 E2B is multimodal; Gallery uses GPU vision + CPU audio.
                        // Text-only models must pass null or the runtime demands an encoder.
                        visionBackend = if (multimodal) Backend.GPU() else null,
                        audioBackend = if (multimodal) Backend.CPU() else null,
                        maxNumTokens = DEFAULT_MAX_TOKENS,
                        // Gallery uses the external files dir for /data/local/tmp models;
                        // the runtime cannot write a cache into the shell-owned tmp dir.
                        cacheDir = if (modelPath.startsWith("/data/local/tmp")) {
                            context.getExternalFilesDir(null)?.absolutePath
                        } else {
                            null
                        },
                    )
                    val engine = Engine(config)
                    engine.initialize()
                    activeEngine = engine
                    activeModelPath = modelPath
                    backendCache[modelPath] = backend
                    Log.i(TAG, "Loaded $modelPath on ${backend.javaClass.simpleName}")
                    return@withLock
                } catch (exception: Exception) {
                    val message = "${backend.javaClass.simpleName}: " +
                        "${exception.javaClass.simpleName}: ${exception.message}"
                    failures += message
                    Log.e(TAG, "Backend failed — $message", exception)
                }
            }
            throw IllegalStateException(
                "All local backends failed for $modelPath:\n" + failures.joinToString("\n")
            )
        }
    }

    /**
     * One-shot multimodal ask: [systemPrompt] + [bitmap] + [text] against the loaded local model.
     *
     * Used by the XR Language Teacher slice. Image goes first, text after, matching Gallery's
     * `LlmChatModelHelper` attachment order. Requires a vision-capable model (e.g. Gemma 4 E2B);
     * text-only models will fail in the native engine and surface as an exception. Returns the
     * full reply text (no streaming: callers here are single-turn).
     */
    suspend fun askWithImage(systemPrompt: String, text: String, bitmap: android.graphics.Bitmap): String =
        withContext(Dispatchers.Default) {
            val engine = activeEngine
                ?: throw IllegalStateException(
                    "No local model loaded. Load a vision model in Settings → Models first."
                )
            val config = ConversationConfig(
                systemInstruction = Contents.of(systemPrompt.take(LOCAL_SYSTEM_PROMPT_CHARS * 4)),
                samplerConfig = SamplerConfig(DEFAULT_TOP_K, DEFAULT_TOP_P, DEFAULT_TEMPERATURE, 0),
                automaticToolCalling = false,
            )
            val conversation = engine.createConversation(config)
            try {
                val contents = Contents.of(
                    listOf(
                        Content.ImageBytes(TgaEncoder.encode(bitmap)),
                        Content.Text(text),
                    )
                )
                val reply = StringBuilder()
                conversation.sendMessageAsync(Message.user(contents)).collect { message ->
                    reply.append(message.streamText())
                }
                reply.toString()
            } finally {
                conversation.cancelProcess()
                conversation.close()
            }
        }

    fun unload() {
        activeEngine?.close()
        activeEngine = null
        activeModelPath = null
    }

    /** True when a local model is loaded and ready for inference. */
    val isReady: Boolean get() = activeEngine != null

    /** Path of the currently loaded local model, if any. */
    val loadedModelPath: String? get() = activeModelPath

    fun isLoaded(modelPath: String): Boolean = activeModelPath == modelPath && activeEngine != null

    private companion object {
        const val TAG = "LocalLiteRtEngine"
        const val MAX_LOCAL_TOOLS = 4
        // Larger than 1k so a bounded prompt fits, but small enough for 8 GB-class RAM.
        // Gallery's Gemma 4 E2B allowlist: 32k context, 4000 output tokens,
        // topK 64 / topP 0.95 / temperature 1.0.
        const val DEFAULT_MAX_TOKENS = 4000
        const val LOCAL_SYSTEM_PROMPT_CHARS = 400
        const val LOCAL_HISTORY_CHARS = 300
        const val DEFAULT_TOP_K = 64
        const val DEFAULT_TOP_P = 0.95
        const val DEFAULT_TEMPERATURE = 1.0
    }
}
