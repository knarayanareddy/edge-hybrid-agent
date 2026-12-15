package com.edgehybrid.agent.decisionlab

import android.content.Context
import android.util.Log
import com.google.mediapipe.tasks.decision.DecisionContext
import com.google.mediapipe.tasks.decision.DecisionMaker
import com.google.mediapipe.tasks.decision.DecisionMakerDelegate
import com.google.mediapipe.tasks.decision.DecisionMakerOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Abstraction over MediaPipe's `DecisionMaker` so the screen stays free of native handles.
 * Ported from Gallery's `MediaPipeDecisionLabRunner` (Apache-2.0), minus the PhotoCheck and
 * Samsung AICore paths: text-only, GPU with CPU fallback.
 */
interface DecisionLabRunner : AutoCloseable {
    val activeDelegateLabel: String
    val isClosed: Boolean get() = false

    /** Compiles and caches option/rubric embeddings for [schemaJson]. */
    suspend fun prewarm(schemaJson: String)

    /** Evaluates [inputText] against [schemaJson]; returns the raw calibrated JSON payload. */
    suspend fun evaluate(inputText: String, schemaJson: String): String
}

@Singleton
class MediaPipeDecisionRunner @Inject constructor(
    @ApplicationContext private val context: Context,
) : DecisionLabRunner {

    private val mutex = Mutex()
    private var maker: DecisionMaker? = null
    private var loadedPath: String? = null

    @Volatile
    override var activeDelegateLabel: String = ""
        private set

    override val isClosed: Boolean get() = maker == null

    /** Absolute path of the currently loaded model, or null when nothing is loaded. */
    val loadedModelPath: String? get() = loadedPath

    /**
     * Loads EmbeddingGemma 2 for the Decision API from [modelPath].
     * Tries GPU first, then CPU (Gallery's fallback order without its NPU branch).
     */
    suspend fun load(modelPath: String): Boolean = withContext(Dispatchers.Default) {
        mutex.withLock {
            maker?.close()
            maker = null
            loadedPath = null
            for (delegate in listOf(DecisionMakerDelegate.GPU, DecisionMakerDelegate.CPU)) {
                try {
                    val options = DecisionMakerOptions.builder()
                        .setModelPath(modelPath)
                        .setMaxNumTokens(DEFAULT_MAX_NUM_TOKENS)
                        .setDelegate(delegate)
                        .build()
                    maker = DecisionMaker.createFromOptions(context.applicationContext, options)
                    loadedPath = modelPath
                    activeDelegateLabel = delegate.name
                    Log.i(TAG, "DecisionMaker initialized on $delegate at $modelPath")
                    return@withLock true
                } catch (e: Exception) {
                    Log.w(TAG, "DecisionMaker init failed on $delegate", e)
                }
            }
            false
        }
    }

    override suspend fun prewarm(schemaJson: String) {
        withContext(Dispatchers.Default) {
            mutex.withLock {
                val engine = maker ?: throw IllegalStateException("DecisionMaker not loaded.")
                engine.prewarmJson(schemaJson)
            }
        }
    }

    override suspend fun evaluate(inputText: String, schemaJson: String): String =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                val engine = maker ?: throw IllegalStateException("DecisionMaker not loaded.")
                val boundedText = inputText.take(DecisionLabSchemaCodec.MAX_INPUT_TEXT_CHARS)
                engine.evaluateJson(DecisionContext(text = boundedText), schemaJson)
            }
        }

    override fun close() {
        // Best-effort synchronous teardown; load/evaluate hold the same native lock via mutex.
        maker?.close()
        maker = null
        loadedPath = null
    }

    companion object {
        private const val TAG = "MediaPipeDecisionRunner"
        private const val DEFAULT_MAX_NUM_TOKENS = 256

        /** Candidate paths tried by the screen, in order (generic file first, then SM8550 build). */
        val DEFAULT_MODEL_PATHS: List<String> = listOf(
            "/data/local/tmp/embeddinggemma-2-740m.litertlm",
            "/data/local/tmp/embeddinggemma-2-sm8550.litertlm",
        )
    }
}
