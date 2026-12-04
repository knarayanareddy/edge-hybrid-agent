package com.edgehybrid.agent.phone

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.wangzan101.mika.cap.phone.shell.adb.AndroidAdb
import com.wangzan101.mika.core.device.adb.AdbPairing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Posts a notification with an inline RemoteInput reply box so the user can enter the
 * 6-digit Wireless Debugging pairing code directly from the notification shade while the
 * Android pairing dialog stays open on screen.
 */
object PairingNotificationHelper {
    const val CHANNEL_ID = "edge_adb_pairing"
    const val NOTIFICATION_ID = 4101
    const val ACTION_PAIR_CODE = "com.edgehybrid.agent.ACTION_ADB_PAIR_CODE"
    const val KEY_PAIR_CODE = "key_adb_pair_code"

    fun showPairingPrompt(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(manager)

        val remoteInput = RemoteInput.Builder(KEY_PAIR_CODE)
            .setLabel("Enter 6-digit pairing code")
            .build()

        val replyIntent = Intent(context, PairingNotificationReceiver::class.java).apply {
            action = ACTION_PAIR_CODE
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val pendingIntent = PendingIntent.getBroadcast(context, 0, replyIntent, flags)

        val action = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send,
            "Enter pairing code",
            pendingIntent
        ).addRemoteInput(remoteInput).build()

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("Wireless Debugging Pairing")
            .setContentText("Keep the pairing dialog open, expand this notification, and enter the 6-digit code.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(false)
            .addAction(action)
            .build()

        manager.notify(NOTIFICATION_ID, notification)
    }

    internal fun updateStatus(context: Context, title: String, message: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(manager)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun ensureChannel(manager: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Wireless Debugging Pairing",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Inline reply for entering the Android Wireless Debugging pairing code"
            }
            manager.createNotificationChannel(channel)
        }
    }
}

class PairingNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != PairingNotificationHelper.ACTION_PAIR_CODE) return
        val results = RemoteInput.getResultsFromIntent(intent) ?: return
        val code = results.getCharSequence(PairingNotificationHelper.KEY_PAIR_CODE)
            ?.toString()
            ?.filter(Char::isDigit)
            ?.take(6)
            .orEmpty()

        if (code.length != 6) {
            PairingNotificationHelper.updateStatus(
                context,
                "Invalid Pairing Code",
                "Please enter the exact 6-digit pairing code."
            )
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                PairingNotificationHelper.updateStatus(
                    context,
                    "Pairing...",
                    "Discovering pairing port and pairing with 127.0.0.1..."
                )
                val port = discoverPairingPortOnce(context)
                if (port == null) {
                    PairingNotificationHelper.updateStatus(
                        context,
                        "Pairing Port Not Found",
                        "Make sure 'Pair device with pairing code' is open in Settings."
                    )
                    return@launch
                }
                val identity = AndroidAdb.pairingIdentity(context.applicationContext)
                AdbPairing(AndroidAdb.tls(identity)).pair("127.0.0.1", port, code)
                PairingNotificationHelper.updateStatus(
                    context,
                    "Pairing Succeeded",
                    "Return to Edge Hybrid Agent and tap 1-Tap Start Background Screen."
                )
            } catch (t: Throwable) {
                PairingNotificationHelper.updateStatus(
                    context,
                    "Pairing Failed",
                    "${t.javaClass.simpleName}: ${t.message ?: "Check pairing dialog and retry"}"
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun discoverPairingPortOnce(context: Context): Int? =
        withTimeoutOrNull(4_000L) {
            suspendCancellableCoroutine { cont ->
                val nsdManager = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
                if (nsdManager == null) {
                    if (cont.isActive) cont.resume(null)
                    return@suspendCancellableCoroutine
                }
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String) {}
                    override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        nsdManager.resolveService(
                            serviceInfo,
                            object : NsdManager.ResolveListener {
                                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                                override fun onServiceResolved(info: NsdServiceInfo) {
                                    if (info.port in 1..65535 && cont.isActive) {
                                        cont.resume(info.port)
                                    }
                                }
                            }
                        )
                    }
                    override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                    override fun onDiscoveryStopped(serviceType: String) {}
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                        if (cont.isActive) cont.resume(null)
                    }
                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                }
                runCatching {
                    nsdManager.discoverServices(AdbMdnsDiscovery.SERVICE_PAIRING, NsdManager.PROTOCOL_DNS_SD, listener)
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
                cont.invokeOnCancellation {
                    runCatching { nsdManager.stopServiceDiscovery(listener) }
                }
            }
        }
}
