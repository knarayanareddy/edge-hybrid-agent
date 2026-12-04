package com.edgehybrid.agent.phone

import com.edgehybrid.agent.tool.ToolExecutionOutcome
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Invoked only inside SystemToolProvider, after the existing gateway and confirmation flow. */
interface BackgroundToolBackend {
    val selected: Boolean
    fun execute(name: String, args: JsonObject): ToolExecutionOutcome
}

object NoBackgroundTools : BackgroundToolBackend {
    override val selected = false
    override fun execute(name: String, args: JsonObject): ToolExecutionOutcome = error("Not selected")
}

object BackgroundToolRouter {
    // These tools either interact with a screen/app or open foreground system UI. Global
    // status queries and device-wide actions remain unchanged.
    val routed = setOf(
        "launch_app", "launch_app_by_name", "open_app", "open_web_url", "open_maps_navigation", "open_camera", "open_gallery", "share_text",
        "get_display_settings", "get_screen_elements", "click_screen_element", "click_screen_coordinates", "type_screen_text",
        "perform_system_key", "scroll_screen", "swipe_screen", "take_screenshot",
        "open_display_settings", "open_battery_settings", "open_modes_and_routines", "open_permission_manager",
        "open_notification_settings", "open_spen_settings", "open_app_settings", "open_wifi_settings",
        "open_security_settings", "open_storage_settings", "open_notification_panel", "open_quick_settings"
    )
    fun intercept(backend: BackgroundToolBackend, name: String, args: JsonObject): ToolExecutionOutcome? {
        if (!backend.selected || name !in routed) return null
        return try { backend.execute(name, args) } catch (_: Exception) {
            failure("Background display operation failed. It was not sent to the foreground screen.")
        }
    }
    fun failure(message: String) = ToolExecutionOutcome(buildJsonObject {
        put("error", message)
        put("screen", "background")
    }.toString(), true)
}
