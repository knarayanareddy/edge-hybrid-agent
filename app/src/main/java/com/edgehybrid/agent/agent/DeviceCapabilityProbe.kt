package com.edgehybrid.agent.agent

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class DeviceMemoryClass { SMALL, EIGHT_GB, TWELVE_GB }

/** Pure classifier; testable on the JVM without Android framework calls. */
internal fun classifyMemory(totalMemGb: Double): DeviceMemoryClass = when {
    totalMemGb >= 10.5 -> DeviceMemoryClass.TWELVE_GB
    totalMemGb >= 6.5 -> DeviceMemoryClass.EIGHT_GB
    else -> DeviceMemoryClass.SMALL
}

data class DeviceProfile(
    val model: String,
    val soc: String,
    val sdk: Int,
    val totalMemGb: Double,
    val freeStorageGb: Double,
    val thermalStatus: Int,
    val memoryClass: DeviceMemoryClass,
)

/** Reports what the attached device actually supports instead of assuming a spec. */
@Singleton
class DeviceCapabilityProbe @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun read(): DeviceProfile {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(info)
        val stat = StatFs(context.filesDir.path)
        @Suppress("DEPRECATION")
        val freeBytes = stat.availableBytes
        val thermal = runCatching {
            (context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).currentThermalStatus
        }.getOrDefault(-1)

        // totalMem reports below the marketing number: an 8 GB device shows ~7 and a
        // 12 GB device ~11. Probe against the reported values, not 8/12.
        val totalGb = info.totalMem / 1_000_000_000.0
        val memoryClass = classifyMemory(totalGb)
        val profile = DeviceProfile(
            model = Build.MODEL,
            soc = Build.SOC_MODEL,
            sdk = Build.VERSION.SDK_INT,
            totalMemGb = totalGb,
            freeStorageGb = freeBytes / 1_000_000_000.0,
            thermalStatus = thermal,
            memoryClass = memoryClass,
        )
        Log.i(TAG, "Device profile: $profile")
        return profile
    }

    companion object {
        const val TAG = "DeviceCapabilityProbe"
    }
}
