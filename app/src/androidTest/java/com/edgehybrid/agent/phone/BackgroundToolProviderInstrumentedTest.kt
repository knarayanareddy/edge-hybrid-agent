package com.edgehybrid.agent.phone

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.edgehybrid.agent.systemactions.SamsungActions
import com.edgehybrid.agent.systemactions.SystemActionHandler
import com.edgehybrid.agent.systemactions.SystemToolProvider
import com.edgehybrid.agent.tool.ToolExecutionOutcome
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackgroundToolProviderInstrumentedTest {
    @Test fun providerDispatchesThroughSelectedBackgroundBackend() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val calls = mutableListOf<String>()
        val backend = object : BackgroundToolBackend {
            override val selected = true
            override fun execute(name: String, args: JsonObject): ToolExecutionOutcome {
                calls.add(name)
                return ToolExecutionOutcome("background", false)
            }
        }
        val provider = SystemToolProvider(SystemActionHandler(context), SamsungActions(context), backgroundTools = backend)
        for (name in listOf("launch_app", "get_screen_elements", "click_screen_coordinates", "type_screen_text", "take_screenshot")) {
            assertEquals("background", provider.execute(name, JsonObject(emptyMap()))?.content)
        }
        assertEquals("background", provider.interceptBackground("open_app", JsonObject(emptyMap()))?.content)
        assertEquals("background", provider.interceptBackground("open_web_url", JsonObject(emptyMap()))?.content)
        assertEquals(7, calls.size)
        assertNull(provider.execute("not_a_tool", JsonObject(emptyMap())))
    }
}
