package com.edgehybrid.agent.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveDataGuardTest {

    @Test
    fun `sensitive reads need consent once per data type`() {
        val guard = SensitiveDataGuard()
        assertEquals(
            setOf(SensitiveDataType.CONTACTS),
            guard.needsReadConsent("c1", "search_contacts"),
        )
        assertTrue(guard.needsReadConsent("c1", "calculate_math").isEmpty())

        guard.allowRead("c1", setOf(SensitiveDataType.CONTACTS))
        assertTrue(guard.needsReadConsent("c1", "search_contacts").isEmpty())
        // Allowing contacts must not allow a different source.
        assertEquals(
            setOf(SensitiveDataType.CALENDAR),
            guard.needsReadConsent("c1", "query_calendar_events"),
        )
    }

    @Test
    fun `consent is scoped to one conversation`() {
        val guard = SensitiveDataGuard()
        guard.allowRead("c1", setOf(SensitiveDataType.CONTACTS))

        assertTrue(guard.needsReadConsent("c1", "search_contacts").isEmpty())
        assertEquals(
            setOf(SensitiveDataType.CONTACTS),
            guard.needsReadConsent("c2", "search_contacts"),
        )
    }

    @Test
    fun `outbound with no UI channel is denied`() {
        val guard = SensitiveDataGuard()
        guard.markInContext("c1", setOf(SensitiveDataType.CONTACTS))

        val decision = guard.checkOutbound("c1", OutboundChannel.CLOUD, userCanConfirm = false)
        assertTrue(decision is SensitiveDataGuard.OutboundDecision.Denied)
        assertTrue(
            (decision as SensitiveDataGuard.OutboundDecision.Denied).reason.contains("no UI channel"),
        )
    }

    @Test
    fun `outbound with a UI channel asks again and can be explicitly approved`() {
        val guard = SensitiveDataGuard()
        guard.markInContext("c1", setOf(SensitiveDataType.CALENDAR))

        val asked = guard.checkOutbound("c1", OutboundChannel.MCP, userCanConfirm = true)
        assertTrue(asked is SensitiveDataGuard.OutboundDecision.RequiresConfirmation)
        val requires = asked as SensitiveDataGuard.OutboundDecision.RequiresConfirmation
        assertEquals(OutboundChannel.MCP, requires.channel)
        assertEquals(setOf(SensitiveDataType.CALENDAR), requires.types)

        val approved = guard.checkOutbound(
            "c1",
            OutboundChannel.MCP,
            userCanConfirm = false,
            explicitlyApproved = true,
        )
        assertEquals(SensitiveDataGuard.OutboundDecision.Allowed, approved)
    }

    @Test
    fun `clean context needs no confirmation even without a UI`() {
        val guard = SensitiveDataGuard()
        assertEquals(
            SensitiveDataGuard.OutboundDecision.Allowed,
            guard.checkOutbound("c1", OutboundChannel.CLOUD, userCanConfirm = false),
        )
    }

    @Test
    fun `clearing a conversation drops both consent and context`() {
        val guard = SensitiveDataGuard()
        guard.allowRead("c1", setOf(SensitiveDataType.CONTACTS))
        guard.markInContext("c1", setOf(SensitiveDataType.CONTACTS))
        guard.clearConversation("c1")

        assertEquals(
            setOf(SensitiveDataType.CONTACTS),
            guard.needsReadConsent("c1", "search_contacts"),
        )
        assertTrue(guard.sensitiveInContext("c1").isEmpty())
    }

    @Test
    fun `active conversation setters use the session id and ignore blanks`() {
        val guard = SensitiveDataGuard()
        guard.activeConversationId = "session-42"
        guard.allowRead(setOf(SensitiveDataType.CONTACTS))
        assertTrue(guard.needsReadConsent("search_contacts").isEmpty())
        assertTrue(guard.needsReadConsent("session-42", "search_contacts").isEmpty())

        guard.activeConversationId = "  "
        assertEquals("session-42", guard.activeConversationId)
        assertFalse(guard.needsReadConsent("other", "search_contacts").isEmpty())
    }
}
