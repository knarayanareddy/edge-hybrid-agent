package com.edgehybrid.agent.rag

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import dagger.hilt.android.qualifiers.ApplicationContext
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.retrieval.universalembedder.UniversalEmbedder
import com.google.mediapipe.tasks.retrieval.universalembedder.UniversalEmbedderOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gallery-style text embedder backed by MediaPipe UniversalEmbedder (EmbeddingGemma 2).
 *
 * This replaces the term-frequency stub in RagContextAugmenter with a real
 * dense embedding (768-dim L2-normalized) from EmbeddingGemma 2.
 */
@Singleton
class MediaPipeTextEmbedder @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context
) : TextEmbedder {

    private val TAG = "MediaPipeTextEmbedder"
    private var embedder: UniversalEmbedder? = null
    override val dimension: Int = 768

    /** Whether the underlying model is currently loaded and ready to embed. */
    val isReady: Boolean get() = embedder != null

    /** Absolute path of the currently loaded model, or null when nothing is loaded. */
    @Volatile
    var loadedModelPath: String? = null
        private set

    /**
     * Initializes the MediaPipe UniversalEmbedder with the given model path.
     *
     * @param modelPath absolute path to the .litertlm file (EmbeddingGemma 2)
     * @return true if initialization succeeded
     */
    suspend fun initialize(modelPath: String): Boolean = withContext(Dispatchers.Default) {
        close()
        // Gallery's allowlist runs the generic EmbeddingGemma 2 file on GPU/CPU.
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath(modelPath)
            .setDelegate(Delegate.GPU)
            .build()

        val options = UniversalEmbedderOptions.builder()
            .setBaseOptions(baseOptions)
            .setL2Normalize(true)
            .setTextDelegate(Delegate.GPU)
            .setVisionDelegate(Delegate.GPU)
            .setAudioDelegate(Delegate.CPU)
            .build()

        try {
            embedder = UniversalEmbedder.createFromOptions(context, options)
            loadedModelPath = modelPath
            Log.i(TAG, "Embedding engine initialized at $modelPath")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize embedder", e)
            false
        }
    }

    /**
     * Generates a 768-dim L2-normalized embedding for the given text.
     *
     * @return FloatArray of size 768, or null if not initialized / error
     */
    override fun embed(text: String): FloatArray? {
        val emb = embedder ?: return null
        return try {
            val result = emb.embedText(text)
            val embeddings = result.embeddings()
            if (embeddings.isEmpty()) return null
            val floatEmb = embeddings[0].floatEmbedding()
            if (floatEmb.size == dimension) floatEmb else null
        } catch (e: Exception) {
            Log.e("MediaPipeTextEmbedder", "embedText failed", e)
            null
        }
    }

    /** Image embedding for Instant Media Search (same 768-dim shared space as text). */
    fun embedImage(bitmap: Bitmap): FloatArray? {
        val emb = embedder ?: return null
        return try {
            val image = BitmapImageBuilder(bitmap).build()
            image.use {
                val result = emb.embedImage(it)
                val embeddings = result.embeddings()
                if (embeddings.isEmpty()) return null
                val vector = embeddings[0].floatEmbedding()
                if (vector.size == dimension) vector else null
            }
        } catch (e: Exception) {
            Log.e(TAG, "embedImage failed", e)
            null
        }
    }

    override fun close() {
        embedder?.close()
        embedder = null
        loadedModelPath = null
    }
}
