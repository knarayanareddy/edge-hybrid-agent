package com.edgehybrid.agent.plugins

import java.security.MessageDigest
import java.util.concurrent.ConcurrentLinkedQueue
import javax.inject.Inject
import javax.inject.Singleton

/** Append-only local audit trail of every plugin call (roadmap 6.6.2). */
@Singleton
class PluginAuditLog @Inject constructor() {
    data class Entry(
        val timestampMillis: Long,
        val pluginId: String,
        val toolName: String,
        /** Hash only — arguments can contain user data or credentials. */
        val argumentsHash: String,
        val status: String,
    )

    private val entries = ConcurrentLinkedQueue<Entry>()

    fun record(
        pluginId: String,
        toolName: String,
        arguments: String,
        status: String,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(arguments.toByteArray(Charsets.UTF_8))
        entries.add(
            Entry(
                timestampMillis = nowMillis,
                pluginId = pluginId,
                toolName = toolName,
                argumentsHash = digest.joinToString("") { "%02x".format(it) },
                status = status,
            )
        )
        while (entries.size > MAX_ENTRIES) entries.poll()
    }

    fun snapshot(): List<Entry> = entries.toList()

    private companion object {
        const val MAX_ENTRIES = 500
    }
}
