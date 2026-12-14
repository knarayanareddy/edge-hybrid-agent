package com.edgehybrid.agent.agent

import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Device data a tool can bring into the conversation context. */
enum class SensitiveDataType(val label: String) {
    CONTACTS("contacts"),
    CALENDAR("calendar"),
    SMS("SMS"),
    NOTIFICATIONS("notifications"),
    SCREEN("screen content"),
    HEALTH("health"),
    FILES("files"),
}

/** Where a context carrying sensitive data would be sent. */
enum class OutboundChannel { SKILL, MCP, CLOUD }

/**
 * Consent state for sensitive device data (roadmap 6.2.1–6.2.3).
 *
 * Two independent rules, both fail-closed:
 *  1. A tool that reads a sensitive source needs consent once per conversation before
 *     that source may be read. Allowing a source does not allow a different source.
 *  2. Once sensitive data is in context, any skill, MCP or cloud call must be
 *     re-confirmed. With no UI channel to ask on, it is denied outright.
 *
 * Consent is host-side state. Model output cannot grant it: nothing here reads tool
 * arguments or provider text.
 */
@Singleton
class SensitiveDataGuard @Inject constructor() {

    private val allowedReads = ConcurrentHashMap<String, MutableSet<SensitiveDataType>>()
    private val contextData = ConcurrentHashMap<String, MutableSet<SensitiveDataType>>()

    /** Set by ChatViewModel from its session id so consent is per conversation. */
    @Volatile
    var activeConversationId: String = DEFAULT_CONVERSATION
        set(value) {
            if (value.isNotBlank()) field = value
        }

    sealed interface OutboundDecision {
        data object Allowed : OutboundDecision

        data class RequiresConfirmation(
            val types: Set<SensitiveDataType>,
            val channel: OutboundChannel,
            val reason: String,
        ) : OutboundDecision

        data class Denied(val reason: String) : OutboundDecision
    }

    /** Which sensitive sources a tool reads. Unknown tools need no data consent here. */
    fun readTypesFor(toolName: String): Set<SensitiveDataType> =
        SENSITIVE_TOOLS[toolName].orEmpty()

    /** Sources this tool still needs consent for in [conversationId]. */
    fun needsReadConsent(conversationId: String, toolName: String): Set<SensitiveDataType> =
        readTypesFor(toolName) - conversationSet(allowedReads, conversationId)

    fun needsReadConsent(toolName: String): Set<SensitiveDataType> =
        needsReadConsent(activeConversationId, toolName)

    /** Grant a source for one conversation only. */
    fun allowRead(conversationId: String, types: Collection<SensitiveDataType>) {
        if (types.isEmpty()) return
        conversationSet(allowedReads, conversationId).addAll(types)
    }

    fun allowRead(types: Collection<SensitiveDataType>) =
        allowRead(activeConversationId, types)

    /** Record that a source's data is now present in this conversation's context. */
    fun markInContext(conversationId: String, types: Collection<SensitiveDataType>) {
        if (types.isEmpty()) return
        conversationSet(contextData, conversationId).addAll(types)
    }

    fun markInContext(types: Collection<SensitiveDataType>) =
        markInContext(activeConversationId, types)

    fun sensitiveInContext(conversationId: String): Set<SensitiveDataType> =
        conversationSet(contextData, conversationId).toSet()

    /**
     * Decide whether context may leave the device.
     *
     * @param userCanConfirm false when there is no UI channel (background/scheduled run).
     * @param explicitlyApproved set only after the user answered a fresh confirmation.
     */
    fun checkOutbound(
        conversationId: String,
        channel: OutboundChannel,
        userCanConfirm: Boolean,
        explicitlyApproved: Boolean = false,
    ): OutboundDecision {
        val types = sensitiveInContext(conversationId)
        if (types.isEmpty() || explicitlyApproved) return OutboundDecision.Allowed
        if (!userCanConfirm) {
            return OutboundDecision.Denied(
                "Sensitive data (${
                    types.joinToString { it.label }
                }) is in context and no UI channel is available to ask; outbound ${
                    channel.name.lowercase()
                } call blocked.",
            )
        }
        return OutboundDecision.RequiresConfirmation(
            types = types,
            channel = channel,
            reason = "This request carries ${types.joinToString { it.label }}. " +
                "Confirm before sending it to ${
                    when (channel) {
                        OutboundChannel.CLOUD -> "the cloud provider"
                        OutboundChannel.MCP -> "an MCP server"
                        OutboundChannel.SKILL -> "a skill script"
                    }
                }.",
        )
    }

    fun checkOutbound(
        channel: OutboundChannel,
        userCanConfirm: Boolean,
        explicitlyApproved: Boolean = false,
    ): OutboundDecision = checkOutbound(activeConversationId, channel, userCanConfirm, explicitlyApproved)

    /** Called when the user leaves or deletes a conversation. */
    fun clearConversation(conversationId: String) {
        allowedReads.remove(conversationId)
        contextData.remove(conversationId)
    }

    private fun conversationSet(
        map: ConcurrentHashMap<String, MutableSet<SensitiveDataType>>,
        conversationId: String,
    ): MutableSet<SensitiveDataType> =
        map.computeIfAbsent(conversationId) { ConcurrentHashMap.newKeySet() }

    companion object {
        const val DEFAULT_CONVERSATION = "default_chat_session"

        /**
         * Static map of the first-party tools that read device data. Dynamic MCP tools
         * are deliberately absent: they are untrusted until the user names a server,
         * and are gated by their own confirmation path in ConfirmationGate.
         */
        val SENSITIVE_TOOLS: Map<String, Set<SensitiveDataType>> = mapOf(
            "search_contacts" to setOf(SensitiveDataType.CONTACTS),
            "query_calendar_events" to setOf(SensitiveDataType.CALENDAR),
            "send_sms" to setOf(SensitiveDataType.SMS),
            "read_device_file" to setOf(SensitiveDataType.FILES),
            "get_screen_elements" to setOf(SensitiveDataType.SCREEN),
            "read_clipboard" to setOf(SensitiveDataType.SCREEN),
        )
    }
}
