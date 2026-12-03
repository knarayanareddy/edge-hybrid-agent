package com.edgehybrid.agent.systemactions

import com.edgehybrid.agent.data.model.FunctionDefinition
import com.edgehybrid.agent.data.model.ToolDefinition
import com.edgehybrid.agent.tool.SkillExecutionException
import com.edgehybrid.agent.tool.ToolExecutionOutcome
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.add

/**
 * Device and settings tools built on [SystemActionHandler] and [SamsungActions].
 *
 * Kept separate from the general web/knowledge skills because these touch the phone the
 * user is holding. Each tool is either:
 *  - a **query**, returning current state to the model, or
 *  - a **settings handoff**, opening a system screen so the user makes the change.
 *
 * There is deliberately no tool here that writes a protected system setting, starts a
 * screen recording, or reads a location fix. Those either need a signature-level
 * permission or are a privacy intrusion the agent should not make unprompted.
 *
 * Risk tiering lives in [com.edgehybrid.agent.agent.ToolConfirmationPolicy]: everything
 * here that changes something is `CONFIRM`, and the pure queries are `AUTO_APPROVE`.
 */
@Singleton
class SystemToolProvider(
    private val systemActions: SystemActionHandler,
    private val samsungActions: SamsungActions,
    private val skillRegistry: com.edgehybrid.agent.skills.MultiTieredSkillRegistry? = null,
    private val screenObservation: com.edgehybrid.agent.hardware.accessibility.ScreenObservationPort =
        com.edgehybrid.agent.hardware.accessibility.ForegroundScreenObservation,
    private val backgroundTools: com.edgehybrid.agent.phone.BackgroundToolBackend =
        com.edgehybrid.agent.phone.NoBackgroundTools
) {

    /** For built-in app-opening aliases dispatched by SkillLoader through the same gateway. */
    fun interceptBackground(name: String, args: JsonObject): ToolExecutionOutcome? =
        com.edgehybrid.agent.phone.BackgroundToolRouter.intercept(backgroundTools, name, args)

    /** Tool name constants, kept in one block so they cannot drift. */
    object Names {
        // ---- multi-tiered skill system ----
        const val ACTIVATE_SKILL = "activate_skill"
        const val LIST_SKILL_DOMAINS = "list_skill_domains"

        // ---- queries ----
        const val GET_BATTERY = "get_battery_status"
        const val GET_STORAGE = "get_storage_status"
        const val GET_MEMORY = "get_memory_status"
        const val GET_DISPLAY = "get_display_settings"
        const val GET_VOLUME = "get_media_volume"
        const val GET_CONNECTIVITY = "get_network_status"
        const val GET_CAMERA_HARDWARE = "get_camera_hardware"
        const val LIST_APPS = "list_installed_apps"
        const val GET_DEVICE_DETAILS = "get_device_details"
        const val GET_SAMSUNG_CAPABILITIES = "get_samsung_capabilities"

        // ---- settings handoffs ----
        const val OPEN_DISPLAY_SETTINGS = "open_display_settings"
        const val OPEN_BATTERY_SETTINGS = "open_battery_settings"
        const val OPEN_MODES_ROUTINES = "open_modes_and_routines"
        const val OPEN_PERMISSION_MANAGER = "open_permission_manager"
        const val OPEN_NOTIFICATION_SETTINGS = "open_notification_settings"
        const val OPEN_SPEN_SETTINGS = "open_spen_settings"
        const val OPEN_APP_SETTINGS = "open_app_settings"
        const val OPEN_WIFI_SETTINGS = "open_wifi_settings"
        const val OPEN_SECURITY_SETTINGS = "open_security_settings"
        const val OPEN_STORAGE_SETTINGS = "open_storage_settings"

        // ---- simple actions & media ----
        const val SET_MEDIA_VOLUME = "set_media_volume"
        const val CONTROL_MEDIA = "control_media"
        const val LAUNCH_APP = "launch_app"
        const val LAUNCH_APP_BY_NAME = "launch_app_by_name"
        const val OPEN_GALLERY = "open_gallery"
        const val SHARE_TEXT = "share_text"
        const val OPEN_NOTIFICATION_PANEL = "open_notification_panel"
        const val OPEN_QUICK_SETTINGS = "open_quick_settings"

        // ---- mobile OS computer use (@oai/sky equivalent) ----
        const val GET_SCREEN_ELEMENTS = "get_screen_elements"
        const val CLICK_SCREEN_ELEMENT = "click_screen_element"
        const val CLICK_SCREEN_COORDINATES = "click_screen_coordinates"
        const val TYPE_SCREEN_TEXT = "type_screen_text"
        const val PERFORM_SYSTEM_KEY = "perform_system_key"
        const val SCROLL_SCREEN = "scroll_screen"
        const val SWIPE_SCREEN = "swipe_screen"
        const val TAKE_SCREENSHOT = "take_screenshot"
    }


    /** Every tool this provider contributes, in catalog order. */
    fun toolDefinitions(): List<ToolDefinition> = buildList {
        add(query(Names.GET_BATTERY, "Get current battery level, charging state, temperature, and battery health."))
        add(query(Names.GET_STORAGE, "Get free and total storage for internal memory and the SD card."))
        add(query(Names.GET_MEMORY, "Get RAM usage and whether the device is under memory pressure."))
        add(query(Names.GET_DISPLAY, "Get screen brightness, resolution, density, and refresh rate."))
        add(query(Names.GET_VOLUME, "Get the current media playback volume as a percentage."))
        add(query(Names.GET_CONNECTIVITY, "Get the active network type, whether the device is online, and Wi-Fi signal strength."))
        add(query(Names.GET_CAMERA_HARDWARE, "List this phone's cameras with megapixels, flash, autofocus, and RAW support. Useful on the S23 Ultra's 200MP main sensor."))
        add(withArg(Names.LIST_APPS, "List apps installed on this phone that can be launched.", "query", "Partial app name to filter by.", "string", required = false))
        add(query(Names.GET_DEVICE_DETAILS, "Get manufacturer, model, Android version, screen size, and whether this is a Galaxy S23 Ultra."))
        add(query(Names.GET_SAMSUNG_CAPABILITIES, "Report which Samsung-specific features are available on this device: S Pen, Bixby, Secure Folder, Modes and Routines, and more."))

        add(handoff(Names.OPEN_DISPLAY_SETTINGS, "Open display settings to change resolution (QHD), brightness, or motion smoothness."))
        add(handoff(Names.OPEN_BATTERY_SETTINGS, "Open battery settings to review power usage and enable battery protection."))
        add(handoff(Names.OPEN_MODES_ROUTINES, "Open Modes and Routines to set up Focus, Driving, Sleeping, or a custom routine."))
        add(handoff(Names.OPEN_PERMISSION_MANAGER, "Open this app's permission settings so you can grant camera, contacts, or calendar access."))
        add(handoff(Names.OPEN_NOTIFICATION_SETTINGS, "Open notification settings to adjust or silence notifications."))
        add(handoff(Names.OPEN_SPEN_SETTINGS, "Open S Pen settings for gestures, shortcuts, and pen behaviour."))
        add(handoff(Names.OPEN_SECURITY_SETTINGS, "Open security settings for lock screen, biometrics, and device protection."))
        add(handoff(Names.OPEN_WIFI_SETTINGS, "Open Wi-Fi settings to join or forget a network."))
        add(handoff(Names.OPEN_STORAGE_SETTINGS, "Open storage settings to review what is using space."))
        add(
            withArg(
                Names.OPEN_APP_SETTINGS, "Open the system settings page for a specific installed app.",
                "package", "App package name, for example com.spotify.music.", "string", required = true
            )
        )

        add(
            withArg(
                Names.SET_MEDIA_VOLUME, "Set the media playback volume as a percentage from 0 to 100.",
                "level", "Target volume percentage, 0 to 100.", "integer", required = true
            )
        )
        add(
            withArg(
                Names.CONTROL_MEDIA, "Control background audio/media playback (play, pause, play_pause, next, previous, stop).",
                "action", "Action to execute: play, pause, play_pause, next, previous, stop.", "string", required = true
            )
        )
        add(
            withArg(
                Names.LAUNCH_APP, "Open an installed app by its package name.",
                "package", "App package name, for example com.spotify.music.", "string", required = true
            )
        )
        add(
            withArg(
                Names.LAUNCH_APP_BY_NAME, "Search and launch an installed app by friendly display name (e.g. Spotify, YouTube, WhatsApp, Camera, Maps).",
                "name", "App display name or keyword to search and launch.", "string", required = true
            )
        )
        add(handoff(Names.OPEN_GALLERY, "Open the photo gallery."))
        add(handoff(Names.OPEN_NOTIFICATION_PANEL, "Pull down the system notification shade."))
        add(handoff(Names.OPEN_QUICK_SETTINGS, "Pull down the system Quick Settings panel."))
        add(
            withArg(
                Names.SHARE_TEXT, "Open the Android share sheet with some text.",
                "text", "The text to share.", "string", required = true
            )
        )

        // ---- mobile OS computer use (@oai/sky equivalent) ----
        add(query(Names.GET_SCREEN_ELEMENTS, "Inspect the active screen UI tree and return visible/clickable elements with numeric IDs, bounds, text, and descriptions."))
        add(
            withArg(
                Names.CLICK_SCREEN_ELEMENT, "Click a specific UI element on screen by its numeric element ID from get_screen_elements.",
                "element_id", "Numeric ID of the UI element to click.", "integer", required = true
            )
        )
        add(
            ToolDefinition(
                function = FunctionDefinition(
                    name = Names.CLICK_SCREEN_COORDINATES,
                    description = "Dispatch a tap gesture to exact screen pixel coordinates (x, y).",
                    parameters = buildJsonObject {
                        put("type", "object")
                        put("properties", buildJsonObject {
                            put("x", buildJsonObject {
                                put("type", "number")
                                put("description", "X screen pixel coordinate.")
                            })
                            put("y", buildJsonObject {
                                put("type", "number")
                                put("description", "Y screen pixel coordinate.")
                            })
                        })
                        put("required", buildJsonArray { add("x"); add("y") })
                        put("additionalProperties", false)
                    }
                )
            )
        )
        add(
            ToolDefinition(
                function = FunctionDefinition(
                    name = Names.TYPE_SCREEN_TEXT,
                    description = "Input text into an on-screen element or focused input field.",
                    parameters = buildJsonObject {
                        put("type", "object")
                        put("properties", buildJsonObject {
                            put("text", buildJsonObject {
                                put("type", "string")
                                put("description", "Text to input.")
                            })
                            put("element_id", buildJsonObject {
                                put("type", "integer")
                                put("description", "Optional target element ID. If omitted, targets currently focused input.")
                            })
                        })
                        put("required", buildJsonArray { add("text") })
                        put("additionalProperties", false)
                    }
                )
            )
        )
        add(
            withArg(
                Names.PERFORM_SYSTEM_KEY, "Perform an Android system navigation key action (back, home, recents, notifications, quick_settings).",
                "action", "System action name: back, home, recents, notifications, quick_settings.", "string", required = true
            )
        )
        add(
            withArg(
                Names.SCROLL_SCREEN, "Scroll the active screen forward/down or backward/up.",
                "direction", "Scroll direction: down, up, forward, backward.", "string", required = false
            )
        )
        add(
            ToolDefinition(
                function = FunctionDefinition(
                    name = Names.SWIPE_SCREEN,
                    description = "Dispatch a swipe gesture between start and end screen coordinates.",
                    parameters = buildJsonObject {
                        put("type", "object")
                        put("properties", buildJsonObject {
                            put("startX", buildJsonObject { put("type", "number"); put("description", "Start X pixel.") })
                            put("startY", buildJsonObject { put("type", "number"); put("description", "Start Y pixel.") })
                            put("endX", buildJsonObject { put("type", "number"); put("description", "End X pixel.") })
                            put("endY", buildJsonObject { put("type", "number"); put("description", "End Y pixel.") })
                            put("durationMs", buildJsonObject { put("type", "integer"); put("description", "Duration in ms (default 300).") })
                        })
                        put("required", buildJsonArray { add("startX"); add("startY"); add("endX"); add("endY") })
                        put("additionalProperties", false)
                    }
                )
            )
        )
        add(query(Names.TAKE_SCREENSHOT, "Capture the current device display screenshot via system accessibility."))

        // ---- multi-tiered skill system ----
        add(
            withArg(
                Names.ACTIVATE_SKILL,
                "Hydrate and load the full multi-step procedural playbook for a specific skill on demand.",
                "skill_name", "Unique identifier of the skill playbook to load.", "string", required = true
            )
        )
        add(
            query(
                Names.LIST_SKILL_DOMAINS,
                "List all multi-tiered skill domains and the capabilities available under each domain."
            )
        )
    }

    /** Tool names this provider can execute. */
    fun toolNames(): Set<String> = toolDefinitions().map { it.function.name }.toSet()

    /**
     * Executes a tool from this provider.
     *
     * @return null when [name] is not one of ours, so the caller can try other providers.
     */
    fun execute(name: String, arguments: JsonObject): ToolExecutionOutcome? {
        if (name !in toolNames()) return null
        com.edgehybrid.agent.phone.BackgroundToolRouter.intercept(backgroundTools, name, arguments)?.let { return it }

        return when (name) {
            Names.GET_BATTERY -> ok("battery", systemActions.batteryStatus().toString())
            Names.GET_STORAGE -> ok("storage", systemActions.storageInfo().toString())
            Names.GET_MEMORY -> ok("memory", systemActions.memoryInfo().toString())
            Names.GET_DISPLAY -> executeGetDisplay()
            Names.GET_VOLUME -> ok(
                "volume",
                buildJsonObject {
                    put("volume_percent", systemActions.mediaVolumePercent())
                }.toString()
            )
            Names.GET_CONNECTIVITY -> ok("connectivity", systemActions.connectivityStatus().toString())
            Names.GET_CAMERA_HARDWARE -> {
                val cameras = systemActions.cameraHardware()
                ok(
                    "cameras",
                    buildJsonObject {
                        // org.json array is already valid JSON; embed it as raw text.
                        put("cameras_raw", cameras.toString())
                        put("count", cameras.length())
                        put("is_galaxy_s23_ultra", samsungActions.isS23Ultra())
                    }.toString()
                )
            }

            Names.LIST_APPS -> executeListApps(arguments)
            Names.GET_DEVICE_DETAILS -> ok(
                "device",
                buildJsonObject {
                    put("device_raw", systemActions.deviceInfo().toString())
                    put("location_permission", systemActions.locationPermissionState())
                }.toString()
            )

            Names.GET_SAMSUNG_CAPABILITIES -> executeSamsungCapabilities()

            Names.OPEN_DISPLAY_SETTINGS -> opened(samsungActions.openDisplaySettings(), "display settings")
            Names.OPEN_BATTERY_SETTINGS -> opened(samsungActions.openBatterySettings(), "battery settings")
            Names.OPEN_MODES_ROUTINES -> opened(samsungActions.openModesAndRoutines(), "Modes and Routines")
            Names.OPEN_PERMISSION_MANAGER -> opened(
                samsungActions.openPermissionManager(), "permission settings"
            )
            Names.OPEN_NOTIFICATION_SETTINGS -> opened(
                samsungActions.openNotificationSettings(), "notification settings"
            )
            Names.OPEN_SPEN_SETTINGS -> opened(samsungActions.openSPenSettings(), "S Pen settings")
            Names.OPEN_SECURITY_SETTINGS -> opened(
                samsungActions.openSecuritySettings(), "security settings"
            )
            Names.OPEN_WIFI_SETTINGS -> opened(samsungActions.openWifiSettings(), "Wi-Fi settings")
            Names.OPEN_STORAGE_SETTINGS -> opened(
                systemActions.openSettingsScreen(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
                "storage settings"
            )

            Names.OPEN_APP_SETTINGS -> {
                val pkg = arguments.str("package")
                    ?: throw SkillExecutionException("App package name is required")
                val success = systemActions.openAppInfo(pkg)
                buildJsonObject {
                    put("package", pkg)
                    put("settings_opened", success)
                    put(
                        "status",
                        if (success) "Opened settings for $pkg"
                        else "Could not open settings for $pkg"
                    )
                }.let { ToolExecutionOutcome(it.toString(), !success) }
            }

            Names.SET_MEDIA_VOLUME -> {
                val level = arguments["level"]?.jsonPrimitive?.intOrNull
                    ?: throw SkillExecutionException("Volume level is required")
                val clamped = level.coerceIn(0, 100)
                val success = systemActions.setMediaVolumePercent(clamped)
                buildJsonObject {
                    put("volume_percent", clamped)
                    put("applied", success)
                    put(
                        "status",
                        if (success) "Media volume set to $clamped%"
                        else "Could not change the media volume"
                    )
                }.let { ToolExecutionOutcome(it.toString(), !success) }
            }

            Names.LAUNCH_APP -> {
                val pkg = arguments.str("package")
                    ?: throw SkillExecutionException("App package name is required")
                val success = samsungActions.launchApp(pkg)
                buildJsonObject {
                    put("package", pkg)
                    put("launched", success)
                    put(
                        "status",
                        if (success) "Opened $pkg"
                        else "Could not open $pkg — it may not be installed or may have no launcher"
                    )
                }.let { ToolExecutionOutcome(it.toString(), !success) }
            }

            Names.LAUNCH_APP_BY_NAME -> executeLaunchAppByName(arguments)
            Names.CONTROL_MEDIA -> executeControlMedia(arguments)
            Names.OPEN_GALLERY -> opened(samsungActions.openGallery(), "gallery")
            Names.OPEN_NOTIFICATION_PANEL -> opened(systemActions.openNotificationShade(), "notification shade")
            Names.OPEN_QUICK_SETTINGS -> opened(systemActions.openQuickSettings(), "Quick Settings")
            Names.SHARE_TEXT -> {
                val text = arguments.str("text")
                    ?: throw SkillExecutionException("Text to share is required")
                val success = samsungActions.shareText(text)
                buildJsonObject {
                    put("share_sheet_opened", success)
                    put("status", if (success) "Share sheet is open" else "Could not open the share sheet")
                }.let { ToolExecutionOutcome(it.toString(), !success) }
            }

            // ---- mobile OS computer use (@oai/sky equivalent) ----
            Names.GET_SCREEN_ELEMENTS -> executeGetScreenElements()
            Names.CLICK_SCREEN_ELEMENT -> executeClickScreenElement(arguments)
            Names.CLICK_SCREEN_COORDINATES -> executeClickScreenCoordinates(arguments)
            Names.TYPE_SCREEN_TEXT -> executeTypeScreenText(arguments)
            Names.PERFORM_SYSTEM_KEY -> executePerformSystemKey(arguments)
            Names.SCROLL_SCREEN -> executeScrollScreen(arguments)
            Names.SWIPE_SCREEN -> executeSwipeScreen(arguments)
            Names.TAKE_SCREENSHOT -> executeTakeScreenshot()

            // ---- multi-tiered skill system ----
            Names.ACTIVATE_SKILL -> executeActivateSkill(arguments)
            Names.LIST_SKILL_DOMAINS -> executeListSkillDomains()

            else -> null

        }
    }

    // ------------------------------------------------------------------ helpers

    private fun executeGetDisplay(): ToolExecutionOutcome {
        val info = systemActions.deviceInfo()
        return ok(
            "display",
            buildJsonObject {
                put("width_px", info.getInt("screen_width_px"))
                put("height_px", info.getInt("screen_height_px"))
                put("density_dpi", info.getInt("density_dpi"))
                put("refresh_rate_hz", info.getInt("refresh_rate_hz"))
                put("brightness_percent", systemActions.screenBrightnessPercent())
                put(
                    "note",
                    "Resolution and refresh rate are read-only; use open_display_settings to change them."
                )
            }.toString()
        )
    }

    private fun executeListApps(arguments: JsonObject): ToolExecutionOutcome {
        val query = arguments.str("query")?.trim()?.takeIf { it.isNotBlank() }
        val apps = systemActions.installedApps(limit = 100)
        val filtered = if (query == null) {
            apps
        } else {
            val needle = query.lowercase()
            val out = org.json.JSONArray()
            for (i in 0 until apps.length()) {
                val app = apps.getJSONObject(i)
                val label = app.optString("label").lowercase()
                val pkg = app.optString("package").lowercase()
                if (label.contains(needle) || pkg.contains(needle)) out.put(app)
            }
            out
        }

        return buildJsonObject {
            put("query", query ?: "")
            put("count", filtered.length())
            put("apps_raw", filtered.toString())
            if (filtered.length() == 0 && query != null) {
                put("message", "No apps matched '$query'")
            }
            put(
                "note",
                "Use the 'package' field with launch_app to open an app."
            )
        }.let { ok("apps", it.toString()) }
    }

    private fun executeSamsungCapabilities(): ToolExecutionOutcome {
        val caps = samsungActions.capabilities()
        return buildJsonObject {
            put("is_galaxy_s23_ultra", samsungActions.isS23Ultra())
            caps.forEach { (key, value) -> put(key, value) }
            put(
                "note",
                "Samsung does not expose an S Pen sensor API to third-party apps, so air gestures cannot be triggered programmatically. S Pen settings are opened instead."
            )
        }.let { ok("capabilities", it.toString()) }
    }

    private fun ok(key: String, payload: String): ToolExecutionOutcome =
        ToolExecutionOutcome(payload, false)

    private fun opened(success: Boolean, what: String): ToolExecutionOutcome =
        buildJsonObject {
            put("opened", success)
            put(
                "status",
                if (success) "Opened $what. Make the change there."
                else "This device does not expose a $what screen."
            )
        }.let { ToolExecutionOutcome(it.toString(), !success) }

    private fun JsonObject.str(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

    // ------------------------------------------------------------------ schema builders

    private fun query(name: String, description: String): ToolDefinition =
        ToolDefinition(
            function = FunctionDefinition(
                name = name,
                description = description,
                parameters = buildJsonObject {
                    put("type", "object")
                    put("properties", buildJsonObject {})
                    put("required", buildJsonArray {})
                    put("additionalProperties", false)
                }
            )
        )

    private fun handoff(name: String, description: String): ToolDefinition =
        query(name, description)

    private fun withArg(
        name: String,
        description: String,
        argName: String,
        argDescription: String,
        argType: String,
        required: Boolean
    ): ToolDefinition = ToolDefinition(
        function = FunctionDefinition(
            name = name,
            description = description,
            parameters = buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    put(argName, buildJsonObject {
                        put("type", argType)
                        put("description", argDescription)
                    })
                })
                put(
                    "required",
                    if (required) {
                        kotlinx.serialization.json.JsonArray(
                            listOf(kotlinx.serialization.json.JsonPrimitive(argName))
                        )
                    } else {
                        kotlinx.serialization.json.JsonArray(emptyList())
                    }
                )
                put("additionalProperties", false)
            }
        )
    )

    private fun executeGetScreenElements(): ToolExecutionOutcome {
        val elements = screenObservation.observe()
            ?: return ToolExecutionOutcome(
                buildJsonObject {
                    put("error", "Accessibility service is not active.")
                    put("message", "Please enable Edge Hybrid Agent in Android Accessibility settings to inspect and control screen.")
                }.toString(),
                isError = true
            )

        return buildJsonObject {
            put("count", elements.size)
            put(
                "elements",
                kotlinx.serialization.json.Json.encodeToJsonElement(
                    kotlinx.serialization.builtins.ListSerializer(
                        com.edgehybrid.agent.hardware.accessibility.ScreenElement.serializer()
                    ),
                    elements
                )
            )
        }.let { ok("screen_elements", it.toString()) }
    }

    private fun executeClickScreenElement(arguments: JsonObject): ToolExecutionOutcome {
        val elementId = arguments["element_id"]?.jsonPrimitive?.intOrNull
            ?: throw SkillExecutionException("Element ID is required")
        val service = com.edgehybrid.agent.hardware.accessibility.EdgeAccessibilityService.instance
            ?: return ToolExecutionOutcome(
                """{"error": "Accessibility service not active"}""",
                isError = true
            )
        val success = service.clickElement(elementId)
        return buildJsonObject {
            put("element_id", elementId)
            put("clicked", success)
            put("status", if (success) "Clicked element $elementId" else "Could not click element $elementId")
        }.let { ToolExecutionOutcome(it.toString(), !success) }
    }

    private fun executeClickScreenCoordinates(arguments: JsonObject): ToolExecutionOutcome {
        val x = arguments["x"]?.jsonPrimitive?.doubleOrNull?.toFloat()
            ?: throw SkillExecutionException("X coordinate is required")
        val y = arguments["y"]?.jsonPrimitive?.doubleOrNull?.toFloat()
            ?: throw SkillExecutionException("Y coordinate is required")
        val service = com.edgehybrid.agent.hardware.accessibility.EdgeAccessibilityService.instance
            ?: return ToolExecutionOutcome(
                """{"error": "Accessibility service not active"}""",
                isError = true
            )
        val success = kotlinx.coroutines.runBlocking { service.clickCoordinates(x, y) }
        return buildJsonObject {
            put("x", x)
            put("y", y)
            put("clicked", success)
            put("status", if (success) "Clicked at ($x, $y)" else "Could not dispatch tap at ($x, $y)")
        }.let { ToolExecutionOutcome(it.toString(), !success) }
    }

    private fun executeTypeScreenText(arguments: JsonObject): ToolExecutionOutcome {
        val text = arguments.str("text")
            ?: throw SkillExecutionException("Text to type is required")
        val elementId = arguments["element_id"]?.jsonPrimitive?.intOrNull
        val service = com.edgehybrid.agent.hardware.accessibility.EdgeAccessibilityService.instance
            ?: return ToolExecutionOutcome(
                """{"error": "Accessibility service not active"}""",
                isError = true
            )
        val success = service.typeText(text, elementId)
        return buildJsonObject {
            put("text", text)
            elementId?.let { put("element_id", it) }
            put("typed", success)
            put("status", if (success) "Typed text successfully" else "Could not input text")
        }.let { ToolExecutionOutcome(it.toString(), !success) }
    }

    private fun executePerformSystemKey(arguments: JsonObject): ToolExecutionOutcome {
        val action = arguments.str("action")
            ?: throw SkillExecutionException("System action is required (e.g. back, home, recents)")
        val service = com.edgehybrid.agent.hardware.accessibility.EdgeAccessibilityService.instance
            ?: return ToolExecutionOutcome(
                """{"error": "Accessibility service not active"}""",
                isError = true
            )
        val success = service.performSystemAction(action)
        return buildJsonObject {
            put("action", action)
            put("performed", success)
            put("status", if (success) "Performed system action '$action'" else "Failed to perform system action '$action'")
        }.let { ToolExecutionOutcome(it.toString(), !success) }
    }

    private fun executeActivateSkill(arguments: JsonObject): ToolExecutionOutcome {
        val skillName = arguments.str("skill_name")
            ?: throw SkillExecutionException("Skill name is required")
        val content = kotlinx.coroutines.runBlocking { skillRegistry?.getPlaybookContent(skillName) }
        return if (content != null) {
            ok(
                "playbook",
                buildJsonObject {
                    put("skill_name", skillName)
                    put("status", "activated")
                    put("playbook", content)
                }.toString()
            )
        } else {
            ok(
                "playbook",
                buildJsonObject {
                    put("skill_name", skillName)
                    put("status", "not_found")
                    put("message", "No procedure playbook found for '$skillName'. Built-in tools can be invoked directly.")
                }.toString()
            )
        }
    }

    private fun executeListSkillDomains(): ToolExecutionOutcome {
        val domains = com.edgehybrid.agent.skills.MultiTieredSkillRegistry.SkillDomain.entries.map { domain ->
            buildJsonObject {
                put("domain", domain.name)
                put("title", domain.title)
                put("description", domain.description)
            }
        }
        return ok(
            "domains",
            buildJsonObject {
                put("count", domains.size)
                put("domains", buildJsonArray {
                    domains.forEach { add(it) }
                })
            }.toString()
        )
    }

    private fun executeControlMedia(arguments: JsonObject): ToolExecutionOutcome {
        val action = arguments.str("action")
            ?: throw SkillExecutionException("Media action is required (play, pause, next, previous, stop)")
        val success = systemActions.controlMedia(action)
        return buildJsonObject {
            put("action", action)
            put("success", success)
            put(
                "status",
                if (success) "Dispatched media action '$action'"
                else "Could not dispatch media action '$action'"
            )
        }.let { ToolExecutionOutcome(it.toString(), !success) }
    }

    private fun executeLaunchAppByName(arguments: JsonObject): ToolExecutionOutcome {
        val name = arguments.str("name")
            ?: throw SkillExecutionException("App name is required")
        val result = systemActions.launchAppByName(name)
        val success = result.optBoolean("launched", false)
        return ToolExecutionOutcome(result.toString(), !success)
    }

    private fun executeScrollScreen(arguments: JsonObject): ToolExecutionOutcome {
        val direction = arguments.str("direction") ?: "down"
        val service = com.edgehybrid.agent.hardware.accessibility.EdgeAccessibilityService.instance
            ?: return ToolExecutionOutcome(
                """{"error": "Accessibility service not active"}""",
                isError = true
            )
        val success = service.scroll(direction)
        return buildJsonObject {
            put("direction", direction)
            put("scrolled", success)
            put("status", if (success) "Scrolled screen $direction" else "Could not scroll screen $direction")
        }.let { ToolExecutionOutcome(it.toString(), !success) }
    }

    private fun executeSwipeScreen(arguments: JsonObject): ToolExecutionOutcome {
        val startX = arguments["startX"]?.jsonPrimitive?.doubleOrNull?.toFloat()
            ?: throw SkillExecutionException("startX is required")
        val startY = arguments["startY"]?.jsonPrimitive?.doubleOrNull?.toFloat()
            ?: throw SkillExecutionException("startY is required")
        val endX = arguments["endX"]?.jsonPrimitive?.doubleOrNull?.toFloat()
            ?: throw SkillExecutionException("endX is required")
        val endY = arguments["endY"]?.jsonPrimitive?.doubleOrNull?.toFloat()
            ?: throw SkillExecutionException("endY is required")
        val durationMs = arguments["durationMs"]?.jsonPrimitive?.intOrNull?.toLong() ?: 300L

        val service = com.edgehybrid.agent.hardware.accessibility.EdgeAccessibilityService.instance
            ?: return ToolExecutionOutcome(
                """{"error": "Accessibility service not active"}""",
                isError = true
            )
        val success = kotlinx.coroutines.runBlocking {
            service.swipe(startX, startY, endX, endY, durationMs)
        }
        return buildJsonObject {
            put("startX", startX)
            put("startY", startY)
            put("endX", endX)
            put("endY", endY)
            put("swiped", success)
            put("status", if (success) "Dispatched swipe gesture" else "Could not dispatch swipe gesture")
        }.let { ToolExecutionOutcome(it.toString(), !success) }
    }

    private fun executeTakeScreenshot(): ToolExecutionOutcome {
        val service = com.edgehybrid.agent.hardware.accessibility.EdgeAccessibilityService.instance
            ?: return ToolExecutionOutcome(
                """{"error": "Accessibility service not active"}""",
                isError = true
            )
        val success = service.performSystemAction("take_screenshot")
        return buildJsonObject {
            put("screenshot_triggered", success)
            put("status", if (success) "Captured screenshot via accessibility" else "Could not capture screenshot")
        }.let { ToolExecutionOutcome(it.toString(), !success) }
    }
}