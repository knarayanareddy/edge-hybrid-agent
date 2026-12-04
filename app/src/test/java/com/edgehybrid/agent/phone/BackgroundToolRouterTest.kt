package com.edgehybrid.agent.phone

import com.edgehybrid.agent.tool.ToolExecutionOutcome
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test

class BackgroundToolRouterTest {
    private class Backend(override var selected: Boolean, val throws: Boolean = false) : BackgroundToolBackend {
        val calls = mutableListOf<String>()
        override fun execute(name: String, args: JsonObject): ToolExecutionOutcome {
            calls.add(name)
            if (throws) error("remote failure")
            return ToolExecutionOutcome("background", false)
        }
    }
    private val args = JsonObject(emptyMap())

    @Test fun selectedRoutesEveryScreenToolAndPreventsForegroundFallback() {
        val backend = Backend(true)
        for (tool in BackgroundToolRouter.routed) {
            assertEquals("background", BackgroundToolRouter.intercept(backend, tool, args)?.content)
        }
        assertEquals(BackgroundToolRouter.routed.size, backend.calls.size)
        assertNull(BackgroundToolRouter.intercept(backend, "get_battery_status", args))
    }

    @Test fun foregroundModeDoesNotIntercept() {
        val backend = Backend(false)
        assertNull(BackgroundToolRouter.intercept(backend, "click_screen_coordinates", args))
        assertTrue(backend.calls.isEmpty())
    }

    @Test fun failedBackgroundOperationIsAnErrorNotFallback() {
        val outcome = BackgroundToolRouter.intercept(Backend(true, true), "click_screen_coordinates", args)
        assertNotNull(outcome)
        assertTrue(outcome!!.isError)
        assertTrue(outcome.content.contains("not sent to the foreground"))
    }
}
