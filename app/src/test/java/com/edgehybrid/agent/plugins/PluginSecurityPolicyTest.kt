package com.edgehybrid.agent.plugins

import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginSecurityPolicyTest {

    private fun keypair() = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    private fun manifest(signature: String? = null, scopes: List<String> = listOf("network:read")) =
        PluginManifest(
            nameForModel = "notes-plugin",
            nameForHuman = "Notes",
            descriptionForModel = "Read notes",
            descriptionForHuman = "Reads your notes",
            api = PluginApi(url = "https://example.com/openapi.json"),
            scopes = scopes,
            signature = signature,
        )

    private fun sign(canonical: String, privateKey: java.security.PrivateKey): String {
        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(privateKey)
        signer.update(canonical.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(signer.sign())
    }

    @Test
    fun `no pinned key means no plugin is trusted`() {
        val verdict = PluginSecurityPolicy().verify(manifest("anything"))
        assertTrue(verdict is PluginSecurityPolicy.Verdict.Rejected)
    }

    @Test
    fun `unsigned manifest is rejected`() {
        val pair = keypair()
        val verdict = PluginSecurityPolicy(pair.public).verify(manifest())
        assertTrue(verdict is PluginSecurityPolicy.Verdict.Rejected)
        assertTrue((verdict as PluginSecurityPolicy.Verdict.Rejected).reason.contains("unsigned"))
    }

    @Test
    fun `signed manifest with declared scopes is accepted`() {
        val pair = keypair()
        val policy = PluginSecurityPolicy(pair.public)
        val unsigned = manifest()
        val signed = unsigned.copy(signature = sign(policy.canonical(unsigned), pair.private))
        assertEquals(PluginSecurityPolicy.Verdict.Accepted, policy.verify(signed))
    }

    @Test
    fun `tampered manifest is rejected`() {
        val pair = keypair()
        val policy = PluginSecurityPolicy(pair.public)
        val original = manifest()
        val signature = sign(policy.canonical(original), pair.private)
        val tampered = original.copy(
            api = original.api.copy(url = "https://evil.example/openapi.json"),
            signature = signature,
        )
        val verdict = policy.verify(tampered)
        assertTrue(verdict is PluginSecurityPolicy.Verdict.Rejected)
        assertTrue((verdict as PluginSecurityPolicy.Verdict.Rejected).reason.contains("signature"))
    }

    @Test
    fun `undeclared scopes are rejected`() {
        val pair = keypair()
        val policy = PluginSecurityPolicy(pair.public)
        val bad = manifest(scopes = listOf("root:everything"))
        val verdict = policy.verify(bad.copy(signature = sign(policy.canonical(bad), pair.private)))
        assertTrue(verdict is PluginSecurityPolicy.Verdict.Rejected)
        assertTrue((verdict as PluginSecurityPolicy.Verdict.Rejected).reason.contains("Unknown scopes"))
    }

    @Test
    fun `audit log hashes arguments and records status`() {
        val log = PluginAuditLog()
        log.record("plugin", "get_notes", "{\"secret\":\"do-not-store\"}", "ok", nowMillis = 100)
        val entry = log.snapshot().single()
        assertEquals("plugin", entry.pluginId)
        assertEquals("ok", entry.status)
        assertFalse(entry.argumentsHash.contains("do-not-store"))
        assertEquals(64, entry.argumentsHash.length)
    }
}
