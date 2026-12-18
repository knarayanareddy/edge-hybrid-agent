package com.edgehybrid.agent.flags

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where chat inference runs. Persisted (not a secret) so the choice survives restarts.
 *
 * CLOUD     - always the configured cloud provider (Gemini / OpenRouter).
 * ON_DEVICE - always the loaded local LiteRT-LM model; no network call.
 * AUTO      - local when a model is loaded, otherwise cloud.
 */
enum class InferenceMode(val prefKey: String, val label: String, val description: String) {
    CLOUD("cloud", "Cloud", "Gemini / OpenRouter. Needs a key; sends prompts off-device."),
    ON_DEVICE("on_device", "On-device", "Local LiteRT-LM model. No network, no key."),
    AUTO("auto", "Auto", "Use the local model when loaded, otherwise cloud.");

    companion object {
        fun fromPrefKey(key: String): InferenceMode =
            entries.firstOrNull { it.prefKey == key } ?: CLOUD
    }
}

@Singleton
class InferenceModeStore @Inject constructor(private val store: FlagStore) {
    var mode: InferenceMode
        get() = InferenceMode.fromPrefKey(store.getString(KEY_MODE, InferenceMode.CLOUD.prefKey))
        set(value) = store.putString(KEY_MODE, value.prefKey)

    companion object {
        private const val KEY_MODE = "inference_mode"
    }
}
