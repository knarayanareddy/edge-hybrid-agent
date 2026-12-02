package com.edgehybrid.agent.scheduled

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduledTaskRunnerTest {
    @Test fun noExecutorNeverReportsOrRecordsSuccess() = runTest {
        val store = ScheduledTaskStore()
        val task = store.tasks.value.first()
        val result = ScheduledTaskRunner(store).runTask(task.id)
        assertTrue(result.contains("No task was run"))
        assertNull(store.tasks.value.first { it.id == task.id }.lastRunTime)
    }

    @Test fun unknownTaskIsReported() = runTest {
        val result = ScheduledTaskRunner(ScheduledTaskStore()).runTask("missing")
        assertEquals("Error: Task with ID 'missing' not found.", result)
    }
}
