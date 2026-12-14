package com.edgehybrid.agent.tool

import com.edgehybrid.agent.agent.ToolConfirmationPolicy
import com.edgehybrid.agent.nativeactions.ActionRiskTier

/** Does the tool change device or remote state, or only read it? */
enum class ToolEffect { READ, WRITE }

/** Rough size of the argument object a small model has to produce. */
enum class ArgumentComplexity { NONE, SIMPLE, MODERATE, COMPLEX }

/**
 * Static metadata for a tool, used to choose what a Tier-0 model is allowed to propose.
 *
 * The confirmation tier is deliberately **not** stored here. It is read from
 * [ToolConfirmationPolicy], the host-side security boundary, so adding a tool to the
 * strict list can never be contradicted by a stale entry in this catalog.
 */
data class ToolTaxonomyEntry(
    val name: String,
    val offlineCapable: Boolean,
    val effect: ToolEffect,
    val argumentComplexity: ArgumentComplexity,
    val confirmationTier: ActionRiskTier,
)

/**
 * Inventory of the first-party tools plus the bundled skills and system queries.
 *
 * Dynamically discovered MCP tools and user-created custom tools are intentionally not
 * listed: they are unknown at build time and inherit the fail-closed CONFIRM tier from
 * [ToolConfirmationPolicy] until a user explicitly enables them.
 */
object ToolTaxonomy {
    private val policy = ToolConfirmationPolicy()

    private data class Spec(
        val name: String,
        val offline: Boolean,
        val effect: ToolEffect,
        val complexity: ArgumentComplexity,
    )

    private fun spec(
        name: String,
        offline: Boolean = true,
        effect: ToolEffect = ToolEffect.READ,
        complexity: ArgumentComplexity = ArgumentComplexity.SIMPLE,
    ) = Spec(name, offline, effect, complexity)

    /** Every statically known tool name, in one place. */
    val all: List<ToolTaxonomyEntry> = buildList {
        // Built-in skills (SkillLoader.BuiltInSkillLoader.listTools)
        add(spec("get_current_weather", offline = false))
        add(spec("convert_temperature"))
        add(spec("search_wikipedia", offline = false))
        add(spec("convert_currency", offline = false))
        add(spec("calculate_math"))
        add(spec("get_world_time"))
        add(spec("get_device_status", complexity = ArgumentComplexity.NONE))
        add(spec("toggle_flashlight", effect = ToolEffect.WRITE, complexity = ArgumentComplexity.NONE))
        add(spec("set_timer", effect = ToolEffect.WRITE))
        add(spec("create_quick_note", effect = ToolEffect.WRITE))
        add(spec("list_quick_notes", complexity = ArgumentComplexity.NONE))
        add(spec("create_calendar_event", effect = ToolEffect.WRITE, complexity = ArgumentComplexity.MODERATE))
        add(spec("query_calendar_events"))
        add(spec("send_telegram_message", offline = false, effect = ToolEffect.WRITE))
        add(spec("send_sms", effect = ToolEffect.WRITE))
        add(spec("search_contacts"))
        add(spec("initiate_phone_call", effect = ToolEffect.WRITE))
        add(spec("draft_email", effect = ToolEffect.WRITE))
        add(spec("control_spotify", effect = ToolEffect.WRITE))
        add(spec("live_web_search", offline = false))
        add(spec("extract_webpage_content", offline = false))
        // Offline in practice: the route data is local and the URL is only rendered.
        add(spec("plan_transit_journey", complexity = ArgumentComplexity.MODERATE))
        add(spec("create_custom_tool", effect = ToolEffect.WRITE, complexity = ArgumentComplexity.COMPLEX))
        add(spec("list_custom_tools", complexity = ArgumentComplexity.NONE))
        add(spec("stage_and_test_tool", effect = ToolEffect.WRITE, complexity = ArgumentComplexity.COMPLEX))
        add(spec("save_staged_tool", effect = ToolEffect.WRITE, complexity = ArgumentComplexity.COMPLEX))
        add(spec("discard_staged_tool", effect = ToolEffect.WRITE))
        add(spec("open_camera", effect = ToolEffect.WRITE, complexity = ArgumentComplexity.NONE))
        add(spec("set_alarm", effect = ToolEffect.WRITE))
        // Writes config + credentials locally; never proposed by Tier-0.
        add(spec("register_mcp_server", effect = ToolEffect.WRITE, complexity = ArgumentComplexity.MODERATE))
        add(spec("list_mcp_servers", complexity = ArgumentComplexity.NONE))
        add(spec("copy_to_clipboard", effect = ToolEffect.WRITE))
        add(spec("read_clipboard", complexity = ArgumentComplexity.NONE))
        add(spec("open_app", effect = ToolEffect.WRITE))
        add(spec("open_maps_navigation", effect = ToolEffect.WRITE, complexity = ArgumentComplexity.MODERATE))
        add(spec("open_web_url", effect = ToolEffect.WRITE))
        add(spec("read_device_file"))
        add(spec("write_device_file", effect = ToolEffect.WRITE))
        add(spec("list_device_files", complexity = ArgumentComplexity.NONE))
        add(spec("vibrate_device", effect = ToolEffect.WRITE, complexity = ArgumentComplexity.NONE))

        // Bundled JS skills (ToolRegistry allowlist). web_extract fetches a page.
        add(spec("skill:calculator.js", effect = ToolEffect.WRITE))
        add(spec("skill:device_info.js", effect = ToolEffect.WRITE))
        add(spec("skill:web_extract.js", offline = false, effect = ToolEffect.WRITE))

        // System queries approved as read-only by ToolConfirmationPolicy.
        add(spec("get_battery_status", complexity = ArgumentComplexity.NONE))
        add(spec("get_storage_status", complexity = ArgumentComplexity.NONE))
        add(spec("get_memory_status", complexity = ArgumentComplexity.NONE))
        add(spec("get_display_settings", complexity = ArgumentComplexity.NONE))
        add(spec("get_media_volume", complexity = ArgumentComplexity.NONE))
        add(spec("get_network_status", complexity = ArgumentComplexity.NONE))
        add(spec("get_camera_hardware", complexity = ArgumentComplexity.NONE))
        add(spec("list_installed_apps", complexity = ArgumentComplexity.NONE))
        add(spec("get_device_details", complexity = ArgumentComplexity.NONE))
        add(spec("get_samsung_capabilities", complexity = ArgumentComplexity.NONE))
        add(spec("get_screen_elements", complexity = ArgumentComplexity.NONE))

        // Skill catalog + accessibility actions (pinned by ToolGateway).
        add(spec("activate_skill"))
        add(spec("list_skill_domains", complexity = ArgumentComplexity.NONE))
        add(spec("click_screen_element", effect = ToolEffect.WRITE))
        add(spec("type_screen_text", effect = ToolEffect.WRITE))
        add(spec("scroll_screen", effect = ToolEffect.WRITE))
        add(spec("perform_system_key", effect = ToolEffect.WRITE))
    }.map { spec ->
        ToolTaxonomyEntry(
            name = spec.name,
            offlineCapable = spec.offline,
            effect = spec.effect,
            argumentComplexity = spec.complexity,
            confirmationTier = policy.tierFor(spec.name),
        )
    }

    /**
     * Highest-frequency offline tools a tiny dispatcher may propose.
     *
     * Deliberately excludes: anything needing a network call, external sends
     * (CONFIRM_STRICT), credential writes, clipboard reads, and complex tool authoring.
     * A Tier-0 proposal still goes through JEV and ConfirmationGate — this set only
     * decides who suggests the call.
     */
    val tier0Names: Set<String> = setOf(
        "get_device_status",
        "calculate_math",
        "convert_temperature",
        "get_world_time",
        "list_quick_notes",
        "query_calendar_events",
        "search_contacts",
        "list_custom_tools",
        "list_mcp_servers",
        "get_screen_elements",
        "list_installed_apps",
        "get_battery_status",
        "get_storage_status",
        "get_memory_status",
        "set_timer",
        "set_alarm",
        "create_quick_note",
        "toggle_flashlight",
        "open_app",
        "copy_to_clipboard",
    )

    fun byName(name: String): ToolTaxonomyEntry? = all.firstOrNull { it.name == name }

    fun tier0(): List<ToolTaxonomyEntry> = all.filter { it.name in tier0Names }
}
