package com.edgehybrid.agent.agent

import com.edgehybrid.agent.data.model.ChatMessage
import com.edgehybrid.agent.data.model.ToolDefinition
import com.edgehybrid.agent.flags.InferenceMode
import com.edgehybrid.agent.flags.InferenceModeStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single inference entry point for the whole app. Routes each chat turn to either the
 * cloud provider or the loaded local model based on the user's persisted [InferenceMode].
 *
 * This is the piece that makes the Cloud / On-device switch real — previously the
 * orchestrator was hard-wired to the cloud engine and the mode badge was static text.
 */
@Singleton
class RoutingInferenceEngine @Inject constructor(
    private val cloud: CloudInferenceEngine,
    private val local: LocalLiteRtEngine,
    private val modeStore: InferenceModeStore,
) : InferenceEngine {

    override fun streamChat(
        messages: List<ChatMessage>,
        tools: List<ToolDefinition>
    ): Flow<CloudStreamEvent> = flow {
        val mode = modeStore.mode
        val useLocal = when (mode) {
            InferenceMode.ON_DEVICE -> true
            InferenceMode.CLOUD -> false
            InferenceMode.AUTO -> local.isReady
        }
        if (useLocal) {
            if (!local.isReady) {
                throw IllegalStateException(
                    "On-device mode needs a local model loaded. Open Settings → Local models and load one."
                )
            }
            emitAll(local.streamChat(messages, tools))
        } else {
            emitAll(cloud.streamChat(messages, tools))
        }
    }
}
