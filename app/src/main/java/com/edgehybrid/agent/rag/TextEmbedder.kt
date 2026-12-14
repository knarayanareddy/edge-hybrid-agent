package com.edgehybrid.agent.rag

/**
 * Port for on-device text embeddings so RAG logic is unit-testable without
 * MediaPipe native libraries or a downloaded model.
 */
interface TextEmbedder : AutoCloseable {
    /** Dimension of the vectors produced by this embedder. */
    val dimension: Int

    /** Returns an embedding for [text], or null when unavailable. */
    fun embed(text: String): FloatArray?
}
