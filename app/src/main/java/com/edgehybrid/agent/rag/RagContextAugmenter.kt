package com.edgehybrid.agent.rag

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Augments user queries with top matching knowledge chunks from OnDeviceVectorStore.
 *
 * Now uses MediaPipe UniversalEmbedder (EmbeddingGemma 2) for dense 768-dim
 * L2-normalized embeddings instead of the term-frequency stub.
 */
@Singleton
class RagContextAugmenter @Inject constructor(
    private val vectorStore: OnDeviceVectorStore,
    private val textEmbedder: TextEmbedder
) {

    suspend fun augmentPromptWithContext(prompt: String): String {
        if (vectorStore.size() == 0) {
            return prompt
        }

        // Generate real embedding for the query
        val queryVector = textEmbedder.embed(prompt) ?: return prompt
        if (queryVector.size != textEmbedder.dimension) return prompt

        val matches = vectorStore.findTopK(queryVector, k = 3)

        if (matches.isEmpty() || matches.first().second <= 0.1f) {
            return prompt
        }

        val contextBlock = buildString {
            append("\n\n### RELEVANT ON-DEVICE CONTEXT:\n")
            matches.forEachIndexed { idx, pair ->
                append("${idx + 1}. [Relevance: ${(pair.second * 100).toInt()}%] ${pair.first.text}\n")
            }
            append("\n")
        }

        return contextBlock + prompt
    }
}
