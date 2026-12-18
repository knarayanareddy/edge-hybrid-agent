package com.edgehybrid.agent.flags

/**
 * One flag per phase of the superapp roadmap (`docs/ROADMAP_REVIEW.md`).
 *
 * Every flag defaults to **OFF**: a phase ships its implementation behind its flag so
 * incomplete work can never leak into the default path. A flag with no consumer yet is
 * intentional — it is the rail the phase will flip on, and the Settings dev menu makes
 * the pending state visible instead of pretending a control does something.
 */
enum class FeatureFlag(
    /** Stable key stored in [FlagStore]. */
    val prefKey: String,
    /** Short label for the dev menu. */
    val label: String,
    /** What flips on when the phase lands. */
    val description: String,
    /** Roadmap phase that owns this flag. */
    val phase: String,
) {
    LOCAL_INFERENCE(
        prefKey = "local_inference",
        label = "Local inference (LiteRT-LM)",
        description = "Bind LocalLiteRtEngine behind InferenceEngine for offline chat.",
        phase = "P1",
    ),
    HYBRID_ROUTER(
        prefKey = "hybrid_router",
        label = "Hybrid router",
        description = "Automatic local/cloud routing with privacy pinning and failover.",
        phase = "P2",
    ),
    TIER0_DISPATCH(
        prefKey = "tier0_dispatch",
        label = "Tier-0 dispatcher",
        description = "270M function-calling model for instant offline tool proposals.",
        phase = "P3",
    ),
    VOICE_VISION(
        prefKey = "voice_vision",
        label = "Voice & vision",
        description = "On-device ASR/TTS session, camera understanding, live translation.",
        phase = "P4",
    ),
    RAG_MEMORY(
        prefKey = "rag_memory",
        label = "Semantic memory (RAG)",
        description = "Wire rag/ into AgentContextProvider with embeddings + citations.",
        phase = "P5",
    ),
    GALLERY_SKILLS(
        prefKey = "gallery_skills",
        label = "Gallery-compatible skills",
        description = "SKILL.md parity with Google AI Edge Gallery, install-from-URL.",
        phase = "P6",
    ),
    COMPUTER_USE(
        prefKey = "computer_use",
        label = "Computer-use agent",
        description = "Accessibility-driven app automation behind the untrusted guard.",
        phase = "P7",
    ),
    PROACTIVE_LAYER(
        prefKey = "proactive_layer",
        label = "Proactive layer",
        description = "Assistant role, quick-settings tile, widget, notification triage.",
        phase = "P8",
    ),
    DOMAIN_PACKS(
        prefKey = "domain_packs",
        label = "Domain packs",
        description = "Skill/tool/eval bundles installed as packs, not core code.",
        phase = "P9",
    ),
    DECISION_LAB(
        prefKey = "decision_lab",
        label = "Decision Lab",
        description = "Gallery Decision API: calibrated yes/no, choice and score answers on-device.",
        phase = "Gallery parity",
    ),
    AUDIO_SCRIBE(
        prefKey = "audio_scribe",
        label = "Audio Scribe",
        description = "Gallery Ask Audio: on-device Parakeet transcription via MediaPipe AudioTranscriber.",
        phase = "Gallery parity",
    ),
    LOCAL_TTS(
        prefKey = "local_tts",
        label = "Local TTS",
        description = "Gallery on-device neural TTS: MediaPipe TextToSpeech (Kokoro / PocketTTS / Phonon).",
        phase = "Gallery parity",
    ),
    VIDEO_MOMENT_FINDER(
        prefKey = "video_moment_finder",
        label = "Video Moment Finder",
        description = "Semantic search over indexed video frames (EmbeddingGemma 2 shared space).",
        phase = "Gallery parity",
    ),
    XR_LANGUAGE_TEACHER(
        prefKey = "xr_language_teacher",
        label = "XR Language Teacher",
        description = "Photo-grounded language lesson replies from the local multimodal model.",
        phase = "Gallery parity",
    );

    companion object {
        fun fromPrefKey(key: String): FeatureFlag? = entries.firstOrNull { it.prefKey == key }
    }
}

/** Routing override kept for the hybrid router (P2); inert until the router exists. */
enum class ForceRoute(val prefKey: String, val label: String) {
    AUTO("auto", "Auto"),
    LOCAL("local", "Force local"),
    CLOUD("cloud", "Force cloud");

    companion object {
        fun fromPrefKey(key: String): ForceRoute = entries.firstOrNull { it.prefKey == key } ?: AUTO
    }
}

/**
 * Minimal key-value persistence for flags. [InMemoryFlagStore] backs unit tests;
 * `SharedPreferencesFlagStore` backs the device.
 */
interface FlagStore {
    fun getBoolean(key: String, default: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
    fun getString(key: String, default: String): String
    fun putString(key: String, value: String)
}

/** Test double: no Android types, safe on the JVM unit-test classpath. */
class InMemoryFlagStore : FlagStore {
    private val booleans = mutableMapOf<String, Boolean>()
    private val strings = mutableMapOf<String, String>()

    override fun getBoolean(key: String, default: Boolean): Boolean = booleans[key] ?: default
    override fun putBoolean(key: String, value: Boolean) {
        booleans[key] = value
    }

    override fun getString(key: String, default: String): String = strings[key] ?: default
    override fun putString(key: String, value: String) {
        strings[key] = value
    }
}

/**
 * Feature-flag rails for the roadmap phases, plus dev-menu state (force-route override).
 *
 * Pure Kotlin: persistence is injected through [FlagStore], so this class is fully
 * unit-testable on the JVM. The Settings screen constructs it with
 * `SharedPreferencesFlagStore(context)`.
 */
class FeatureFlags(private val store: FlagStore = InMemoryFlagStore()) {

    fun isEnabled(flag: FeatureFlag): Boolean = store.getBoolean(flag.prefKey, false)

    fun setEnabled(flag: FeatureFlag, enabled: Boolean) = store.putBoolean(flag.prefKey, enabled)

    /** Every flag with its current state, in declaration order. */
    fun snapshot(): Map<FeatureFlag, Boolean> = FeatureFlag.entries.associateWith { isEnabled(it) }

    var forceRoute: ForceRoute
        get() = ForceRoute.fromPrefKey(store.getString(KEY_FORCE_ROUTE, ForceRoute.AUTO.prefKey))
        set(value) = store.putString(KEY_FORCE_ROUTE, value.prefKey)

    /** Plain-text dump for the dev menu's "copy diagnostics" action (no secrets). */
    fun flagSummary(): String =
        buildString {
            appendLine("force_route=${forceRoute.prefKey}")
            snapshot().forEach { (flag, on) -> appendLine("${flag.prefKey}=${if (on) "on" else "off"}") }
        }

    companion object {
        const val KEY_FORCE_ROUTE = "force_route"
    }
}
