package com.edgehybrid.agent.phone

import android.content.Context
import android.hardware.display.DisplayManager
import com.wangzan101.mika.cap.phone.display.AgentDisplay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** One manually started display per Edge process. All operations are serialized. */
object EmbeddedDisplay {
    private val mutex = Mutex()
    private val mutableDisplay = MutableStateFlow<AgentDisplay?>(null)
    val display = mutableDisplay.asStateFlow()
    private val mutableSelected = MutableStateFlow(false)
    val selected = mutableSelected.asStateFlow()

    /** Explicitly return subsequent actions to the foreground. */
    fun selectForeground() { mutableSelected.value = false }

    init {
        // Keep cleanup active even after the user leaves the setup page.
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            EmbeddedPhoneHelper.shell.collect { if (it == null) stop() }
        }
    }

    suspend fun start(context: Context) = mutex.withLock {
        if (mutableDisplay.value != null) return@withLock
        val shell = EmbeddedPhoneHelper.shell.value ?: error("Start the phone helper first")
        val manager = context.getSystemService(DisplayManager::class.java)
        val density = context.resources.displayMetrics.densityDpi.coerceIn(72, 1000)
        val display = withContext(Dispatchers.IO) { AgentDisplay(shell, 720, 1280, density, manager) }
        // Do not publish a display belonging to a helper that died during creation.
        if (EmbeddedPhoneHelper.shell.value?.asBinder() != shell.asBinder()) {
            withContext(Dispatchers.IO) { display.release() }
            error("Phone helper disconnected while creating the display")
        }
        com.edgehybrid.agent.hardware.accessibility.EdgeAccessibilityService.instance?.clearBackgroundSnapshot()
        mutableDisplay.value = display
        mutableSelected.value = true
    }

    suspend fun stop() = mutex.withLock {
        val display = mutableDisplay.value
        mutableDisplay.value = null
        com.edgehybrid.agent.hardware.accessibility.EdgeAccessibilityService.instance?.clearBackgroundSnapshot()
        if (display != null) withContext(Dispatchers.IO) { display.release() }
    }
}
