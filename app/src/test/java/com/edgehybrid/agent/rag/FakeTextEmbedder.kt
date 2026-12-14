package com.edgehybrid.agent.rag

/** Deterministic fake for JVM tests — no MediaPipe native libraries needed. */
class FakeTextEmbedder(override val dimension: Int = 64) : TextEmbedder {
    override fun embed(text: String): FloatArray {
        val vector = FloatArray(dimension)
        text.lowercase().split("\\W+".toRegex()).filter { it.isNotBlank() }.forEach { word ->
            val index = (word.hashCode() and 0x7FFFFFFF) % dimension
            vector[index] += 1f
        }
        val norm = kotlin.math.sqrt(vector.sumOf { (it * it).toDouble() }).toFloat()
        if (norm > 0f) for (i in vector.indices) vector[i] /= norm
        return vector
    }

    override fun close() = Unit
}
