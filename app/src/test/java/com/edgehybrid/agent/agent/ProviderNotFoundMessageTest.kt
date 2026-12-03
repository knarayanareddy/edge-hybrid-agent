package com.edgehybrid.agent.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderNotFoundMessageTest {
    @Test fun classifiesToolEndpointWithoutEchoingProviderText() {
        val message = ProviderNotFoundMessage.describe("openrouter", "No endpoints found that support tool use. secret-test-value")
        assertTrue(message.contains("OpenRouter"))
        assertTrue(message.contains("tool-enabled"))
        assertFalse(message.contains("secret-test-value"))
    }
    @Test fun classifiesPrivacyAndUnknownErrors() {
        assertTrue(ProviderNotFoundMessage.describe("openrouter", "No endpoints found matching your data policy").contains("privacy"))
        assertEquals("The cloud provider returned HTTP 404. The requested model or endpoint was not found. Check the model and provider settings.", ProviderNotFoundMessage.describe(null, "unexpected"))
    }
}
