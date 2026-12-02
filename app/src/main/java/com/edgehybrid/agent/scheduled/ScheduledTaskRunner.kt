package com.edgehybrid.agent.scheduled

import com.edgehybrid.agent.agent.CloudStreamEvent
import com.edgehybrid.agent.agent.InferenceEngine
import com.edgehybrid.agent.data.model.ChatMessage
import com.edgehybrid.agent.tool.ToolGateway
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ScheduledTaskRunner(
    private val taskStore: ScheduledTaskStore,
    private val toolGateway: ToolGateway?,
    private val inferenceEngine: InferenceEngine?,
    private val infoBoxStore: com.edgehybrid.agent.infobox.InfoBoxStore? = null
) {
    @Inject
    constructor(
        taskStore: ScheduledTaskStore,
        toolGateway: ToolGateway,
        infoBoxStore: com.edgehybrid.agent.infobox.InfoBoxStore
    ) : this(taskStore, toolGateway, null, infoBoxStore)

    constructor(taskStore: ScheduledTaskStore) : this(taskStore, null, null, null)

    /**
     * Reports that execution is unavailable until a background executor is implemented.
     * Does not mark the task as run.
     */
    suspend fun runTask(taskId: String): String = withContext(Dispatchers.IO) {
        val task = taskStore.tasks.value.firstOrNull { it.id == taskId }
            ?: return@withContext "Error: Task with ID '$taskId' not found."

        // Scheduling and tool execution are not yet wired to a background executor.
        // Do not claim success or send an incomplete task to a model.
        val outcome = "Unavailable: scheduled task execution is not implemented. No task was run."

        outcome
    }
}
