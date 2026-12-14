package com.edgehybrid.agent.plugins

import java.security.PublicKey
import java.security.Signature
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/** Fail-closed checks applied before an external plugin is registered (roadmap 6.6.1). */
@Singleton
class PluginSecurityPolicy @Inject constructor(
    /** Pin the vendor key in real builds. Null means no plugin is trusted. */
    private val trustedKey: PublicKey? = null
) {
    sealed interface Verdict {
        data object Accepted : Verdict
        data class Rejected(val reason: String) : Verdict
    }

    /** Stable byte string covered by the signature. Field order is intentional. */
    fun canonical(manifest: PluginManifest): String = buildString {
        append(manifest.nameForModel).append('\n')
        append(manifest.nameForHuman).append('\n')
        append(manifest.api.url).append('\n')
        append(manifest.scopes.sorted().joinToString(","))
    }

    fun verify(manifest: PluginManifest): Verdict {
        val key = trustedKey
            ?: return Verdict.Rejected("No pinned plugin signing key is configured.")
        val signature = manifest.signature?.takeIf { it.isNotBlank() }
            ?: return Verdict.Rejected("Plugin manifest is unsigned.")
        if (manifest.scopes.isEmpty()) {
            return Verdict.Rejected("Plugin manifest declares no scopes.")
        }
        val unknown = manifest.scopes.filter { it !in KNOWN_SCOPES }
        if (unknown.isNotEmpty()) {
            return Verdict.Rejected("Unknown scopes: ${unknown.joinToString()}")
        }
        val ok = runCatching {
            Signature.getInstance("SHA256withRSA").apply {
                initVerify(key)
                update(canonical(manifest).toByteArray(Charsets.UTF_8))
            }.verify(Base64.getDecoder().decode(signature))
        }.getOrDefault(false)
        return if (ok) Verdict.Accepted
        else Verdict.Rejected("Plugin signature does not match the pinned key.")
    }

    companion object {
        /** Only these capabilities may be declared; a plugin cannot invent a scope. */
        val KNOWN_SCOPES = setOf(
            "network:read",
            "network:write",
            "calendar:read",
            "contacts:read",
            "memory:read",
        )
    }
}
