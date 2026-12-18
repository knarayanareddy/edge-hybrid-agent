package com.edgehybrid.agent.flags

/**
 * Persists the model paths chosen in the unified "Local models & features" screen.
 * No secrets — just paths to local `.litertlm` files — so plain SharedPreferences is fine
 * (reuses the same [FlagStore] backing the feature flags).
 */
class ModelSelectionStore(private val store: FlagStore) {
    var llmModelPath: String?
        get() = store.getString(KEY_LLM, "").takeIf { it.isNotBlank() }
        set(value) = store.putString(KEY_LLM, value ?: "")

    var asrModelPath: String?
        get() = store.getString(KEY_ASR, "").takeIf { it.isNotBlank() }
        set(value) = store.putString(KEY_ASR, value ?: "")

    var embeddingModelPath: String?
        get() = store.getString(KEY_EMBEDDING, "").takeIf { it.isNotBlank() }
        set(value) = store.putString(KEY_EMBEDDING, value ?: "")

    var ttsModelPath: String?
        get() = store.getString(KEY_TTS, "").takeIf { it.isNotBlank() }
        set(value) = store.putString(KEY_TTS, value ?: "")

    companion object {
        private const val KEY_LLM = "selected_llm_model_path"
        private const val KEY_ASR = "selected_asr_model_path"
        private const val KEY_EMBEDDING = "selected_embedding_model_path"
        private const val KEY_TTS = "selected_tts_model_path"
    }
}
