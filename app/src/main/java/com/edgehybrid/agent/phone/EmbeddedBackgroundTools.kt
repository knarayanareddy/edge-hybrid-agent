package com.edgehybrid.agent.phone

import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import com.edgehybrid.agent.hardware.accessibility.EdgeAccessibilityService
import com.edgehybrid.agent.hardware.accessibility.ScreenElement
import com.edgehybrid.agent.tool.ToolExecutionOutcome
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Background operations are entered only through SystemToolProvider and its normal gateway. */
class EmbeddedBackgroundTools(private val context: Context) : BackgroundToolBackend {
    override val selected: Boolean get() = EmbeddedDisplay.selected.value

    override fun execute(name: String, args: JsonObject): ToolExecutionOutcome {
        val display = EmbeddedDisplay.display.value ?: return fail("Background screen is unavailable. Restart it or stop it to use the foreground.")
        val shell = EmbeddedPhoneHelper.shell.value ?: return fail("Phone helper disconnected. Restart it or stop the background screen.")
        val id = display.displayId
        fun string(key: String) = args[key]?.jsonPrimitive?.contentOrNull
        fun number(key: String) = args[key]?.jsonPrimitive?.doubleOrNull
        fun integer(key: String) = args[key]?.jsonPrimitive?.intOrNull
        fun point(x: Double?, y: Double?): Pair<Int, Int>? {
            if (x == null || y == null || !x.isFinite() || !y.isFinite() || x < 0 || y < 0 || x >= display.width || y >= display.height) return null
            return x.toInt() to y.toInt()
        }
        fun result(action: String, ok: Boolean) = ToolExecutionOutcome(buildJsonObject {
            put("screen", "background"); put("display_id", id); put("action", action); put("success", ok)
        }.toString(), !ok)
        fun swipe(a: Pair<Int, Int>, b: Pair<Int, Int>, ms: Long): Boolean =
            shell.injectStroke(id, intArrayOf(a.first, b.first), intArrayOf(a.second, b.second), longArrayOf(0, ms))

        return when (name) {
            "get_display_settings" -> ToolExecutionOutcome(buildJsonObject {
                put("screen", "background"); put("display_id", id)
                put("width_px", display.width); put("height_px", display.height)
                put("note", "Coordinates use the background display's logical pixels.")
            }.toString(), false)
            "launch_app", "launch_app_by_name", "open_app" -> {
                val pkg = when (name) {
                    "launch_app" -> string("package")
                    "open_app" -> resolveApp(string("app_name"))
                    else -> resolveApp(string("name"))
                }
                if (pkg.isNullOrBlank()) return fail("Provide an installed package, or an unambiguous installed app name.")
                val code = shell.startApp(id, pkg)
                val description = when (code) {
                    0 -> "App started on background display."
                    1 -> "App is in use on the foreground screen; not moved."
                    2 -> "No launchable app found."
                    else -> "App could not be started on background display."
                }
                ToolExecutionOutcome(buildJsonObject { put("screen", "background"); put("display_id", id); put("package", pkg); put("launched", code == 0); put("status", description) }.toString(), code != 0)
            }
            "get_screen_elements" -> {
                val service = EdgeAccessibilityService.instance ?: return fail("Enable Edge's accessibility service to inspect the background screen.")
                val elements = service.inspectDisplay(id) ?: return fail("Background accessibility windows are unavailable; no foreground screen was inspected.")
                ToolExecutionOutcome(buildJsonObject {
                    put("screen", "background"); put("display_id", id); put("count", elements.size)
                    put("elements", Json.encodeToJsonElement(ListSerializer(ScreenElement.serializer()), elements))
                }.toString(), false)
            }
            "click_screen_element" -> {
                val element = integer("element_id") ?: return fail("An element ID is required.")
                val service = EdgeAccessibilityService.instance ?: return fail("Accessibility service is unavailable.")
                result(name, service.backgroundNodeAction(id, element, null))
            }
            "type_screen_text" -> {
                val text = string("text") ?: return fail("Text is required.")
                val service = EdgeAccessibilityService.instance ?: return fail("Accessibility service is unavailable.")
                result(name, service.backgroundNodeAction(id, integer("element_id"), text))
            }
            "click_screen_coordinates" -> {
                val p = point(number("x"), number("y")) ?: return fail("Coordinates must be inside the background display.")
                result(name, shell.injectTap(id, p.first, p.second))
            }
            "swipe_screen" -> {
                val a = point(number("startX"), number("startY")) ?: return fail("Start coordinates must be inside the background display.")
                val b = point(number("endX"), number("endY")) ?: return fail("End coordinates must be inside the background display.")
                val duration = (integer("durationMs") ?: 300).toLong()
                if (duration !in 1..10_000) return fail("Swipe duration must be between 1 and 10000 ms.")
                result(name, swipe(a, b, duration))
            }
            "scroll_screen" -> {
                val direction = string("direction")?.lowercase() ?: "down"
                val down = when (direction) { "down", "forward", "next" -> true; "up", "backward", "prev" -> false; else -> return fail("Unsupported scroll direction.") }
                val x = display.width / 2
                val top = display.height / 4
                val bottom = display.height * 3 / 4
                result(name, swipe(x to if (down) bottom else top, x to if (down) top else bottom, 400))
            }
            "perform_system_key" -> {
                if (string("action")?.lowercase() != "back") return fail("Only Back is supported on the background display; global keys are not sent to the foreground.")
                result(name, shell.injectKey(id, KeyEvent.KEYCODE_BACK))
            }
            "take_screenshot" -> fail("Background image preview is available in Phone setup, but image delivery to the agent is not yet supported.")
            else -> fail("This tool cannot yet open its UI on the background display. It was not sent to the foreground.")
        }
    }

    private fun resolveApp(query: String?): String? {
        if (query.isNullOrBlank()) return null
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = pm.queryIntentActivities(intent, 0).map { it.activityInfo.packageName to it.loadLabel(pm).toString() }.distinctBy { it.first }
        val exact = matches.filter { it.second.equals(query.trim(), true) || it.first.equals(query.trim(), true) }
        if (exact.size == 1) return exact.single().first
        if (exact.size > 1) return null
        return matches.filter { it.second.contains(query.trim(), true) }.singleOrNull()?.first
    }

    private fun fail(message: String) = BackgroundToolRouter.failure(message)
}
