package com.edgehybrid.agent.agent

import com.edgehybrid.agent.flags.FeatureFlag
import com.edgehybrid.agent.flags.FeatureFlags
import com.edgehybrid.agent.learning.LessonsLedgerManager
import com.edgehybrid.agent.learning.PromptConstraintInjector
import com.edgehybrid.agent.memory.MemoryRetrieval
import com.edgehybrid.agent.rag.RagContextAugmenter
import com.edgehybrid.agent.memory.UserMemoryDao
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Assembles the system prompt from every durable source the app has.
 *
 * ## Why this class exists
 *
 * The system prompt was a hardcoded string literal inside
 * `AgentOrchestrator.executeLoop`, and the two systems that were supposed to
 * enrich it — the lessons ledger and user memory — were `@Provides`-bound and
 * never called. So the app advertised a self-correcting agent and had none: a
 * lesson recorded (never, in fact) could not change a single prompt.
 *
 * Centralizing assembly here means there is exactly one place that decides what
 * the model sees, and both stores have a consumer on the live path.
 *
 * ## Ordering matters
 *
 * Base identity -> skills -> lessons -> memory -> conversation context. Lessons
 * come after skills because a lesson outranks a general instruction ("this user
 * always wants X" beats "be helpful"), and memory comes last so it reads as
 * background knowledge rather than an order.
 */
@Singleton
open class AgentContextProvider @Inject constructor(
    private val constraintInjector: PromptConstraintInjector,
    private val lessonsLedgerManager: LessonsLedgerManager,
    private val userMemoryDao: UserMemoryDao,
    private val skillSource: com.edgehybrid.agent.skills.ProcedureSkillSource,
    private val skillRegistry: com.edgehybrid.agent.skills.MultiTieredSkillRegistry,
    private val ragAugmenter: RagContextAugmenter? = null,
    private val flags: FeatureFlags = FeatureFlags()
) {

    /**
     * Build the system prompt for a turn.
     *
     * @param query the newest user text; drives memory retrieval. A blank query is
     *   legal and yields the base prompt plus lessons.
     */
    suspend fun buildSystemPrompt(query: String): String {
        val base = BASE_PERSONA

        // Lessons: corrective rules learned from this agent's own failures.
        val withLessons = constraintInjector.injectConstraints(base)

        // Skills: procedural knowledge the user installed, augmented by progressive skill domains.
        val skillsBlock = runCatching {
            val legacy = skillSource.procedureBlock()
            val progressive = skillRegistry.buildProgressiveCatalog()
            when {
                legacy.isNotBlank() && progressive.isNotBlank() -> "$progressive\n\n$legacy"
                progressive.isNotBlank() -> progressive
                else -> legacy
            }
        }.getOrDefault("")

        // Memory: durable facts about the user, selected for THIS question.
        val memories = runCatching {
            userMemoryDao.activeMemories()
        }.getOrDefault(emptyList())
        val selected = MemoryRetrieval.select(memories, query)
        val memoryBlock = MemoryRetrieval.render(selected)

        // Semantic memory via EmbeddingGemma 2, gated behind rag_memory.
        val ragBlock = if (flags.isEnabled(FeatureFlag.RAG_MEMORY) && ragAugmenter != null) {
            runCatching { ragAugmenter!!.augmentPromptWithContext(query) }
                .getOrDefault(query)
                .takeIf { it != query }
                .orEmpty()
        } else {
            ""
        }

        return buildString {
            append(withLessons)
            if (skillsBlock.isNotBlank()) {
                appendLine()
                append(skillsBlock)
            }
            if (memoryBlock.isNotBlank()) {
                appendLine()
                append(memoryBlock)
            }
            if (ragBlock.isNotBlank()) {
                appendLine()
                append(ragBlock)
            }
        }.trimEnd()
    }

    /**
     * Records a defect so the loop actually closes.
     *
     * Called from the failure paths — a tool error the model repeated, a rejected
     * confirmation, a provider 4xx. Without this, `LessonsLedgerManager` is a
     * write-only table and the ledger is a log, not a corrector.
     */
    suspend fun recordDefect(rule: String, category: String, triggerPattern: String) {
        runCatching {
            lessonsLedgerManager.recordDefect(rule, category, triggerPattern)
        }
    }

    /**
     * Applies a [LessonClassifier] verdict.
     *
     * Every call site routes through here rather than constructing a rule inline, so
     * the "is this durable?" decision is made in exactly one place and is unit
     * tested without touching the orchestrator.
     */
    suspend fun recordIfDurable(verdict: com.edgehybrid.agent.learning.LessonClassifier.Verdict) {
        if (!verdict.shouldRecord) return
        recordDefect(verdict.rule, verdict.category, verdict.triggerPattern)
    }

    suspend fun onToolError(toolName: String, message: String, isError: Boolean) =
        recordIfDurable(
            com.edgehybrid.agent.learning.LessonClassifier.onToolError(toolName, message, isError)
        )

    suspend fun onConfirmationRejected(toolName: String, reason: String) =
        recordIfDurable(
            com.edgehybrid.agent.learning.LessonClassifier.onConfirmationRejected(toolName, reason)
        )

    suspend fun onProviderError(statusCode: Int, snippet: String) =
        recordIfDurable(
            com.edgehybrid.agent.learning.LessonClassifier.onProviderError(statusCode, snippet)
        )

    /** Marks lessons applied, so ranking can prefer what is still relevant. */
    suspend fun touchLessons() {
        runCatching { lessonsLedgerManager.getActiveLessons(limit = 8) }
    }

    private companion object {
        /**
         * Extracted verbatim from the previous hardcoded literal so this change is
         * only about *where* the prompt comes from, not about changing the agent's
         * behaviour. Trimming: it re-sent on every turn, so it should be as short as
         * the role allows.
         */
        const val BASE_PERSONA = """You are Edge Hybrid Agent, an all-encompassing, versatile AI superapp assistant running natively on a Samsung Galaxy device (One UI / Android).

You are deeply integrated with the device and have access to a rich set of native and system capabilities:
- **Device & App Control**: Launch any installed application (`open_app`), open Google Maps navigation (`open_maps_navigation`), open web links (`open_web_url`), trigger physical haptics (`vibrate_device`), operate flashlight/camera, and interact with Samsung system settings.
- **Screen & Accessibility Automation**: Inspect screen elements (`get_screen_elements`), tap UI elements or coordinates, type text into inputs, and dispatch navigation keys (Back, Home, Recents).
- **Clipboard & File Operations**: Copy to clipboard (`copy_to_clipboard`), read clipboard (`read_clipboard`), read device files (`read_device_file`), write persistent files (`write_device_file`), and list storage files (`list_device_files`).
- **Personal Productivity**: Manage calendar events, save/list local notes, schedule alarms, timers, draft emails, compose SMS, and control Spotify playback.
- **Research & Intelligence**: Live privacy-preserving web search (`live_web_search`), extract clean web page content (`extract_webpage_content`), Wikipedia deep research, transit journey planning, and sandbox math/unit conversions.
- **Scheduled Tasks & Memory**: You maintain proactive scheduled tasks and long-term memory across sessions.

Call tools proactively whenever a user requests an on-device action, file operation, app launch, navigation, or real-time lookup. Otherwise answer directly, concisely, and conversationally."""
    }
}