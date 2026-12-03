package com.edgehybrid.agent.agent

/** Classify known errors without displaying arbitrary provider text or credentials. */
internal object ProviderNotFoundMessage {
    fun describe(provider: String?, response: String): String {
        val name = when (provider) {
            "openrouter" -> "OpenRouter"
            "google_ai_studio" -> "Google AI Studio"
            else -> "The cloud provider"
        }
        val text = response.lowercase()
        val reason = when {
            "tool" in text && ("endpoint" in text || "support" in text) ->
                "No available endpoint supports the tool-enabled request. Choose a tool-capable model."
            "data policy" in text || "privacy" in text ->
                "No endpoint matched the account's privacy or data policy settings. Check those settings with the provider."
            "no endpoints" in text || "no endpoint" in text ->
                "No eligible endpoint was found for this request. Check model availability and account routing settings."
            else -> "The requested model or endpoint was not found. Check the model and provider settings."
        }
        return "$name returned HTTP 404. $reason"
    }
}
