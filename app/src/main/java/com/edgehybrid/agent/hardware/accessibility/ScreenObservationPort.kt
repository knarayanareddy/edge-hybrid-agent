package com.edgehybrid.agent.hardware.accessibility

/** Observation boundary for a future phone automation backend.
 * Null means that the backend is unavailable, not that the screen is empty.
 * This port deliberately does not execute actions or bypass the agent's tool gate.
 */
fun interface ScreenObservationPort {
    fun observe(): List<ScreenElement>?
}

/** Current foreground Android implementation; no wireless-debugging helper is installed. */
object ForegroundScreenObservation : ScreenObservationPort {
    override fun observe(): List<ScreenElement>? =
        EdgeAccessibilityService.instance?.inspectScreen()
}
