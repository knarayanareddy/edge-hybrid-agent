package com.edgehybrid.agent.phone

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import android.os.SystemClock
import com.wangzan101.mika.cap.phone.shell.adb.AndroidAdb
import com.wangzan101.mika.core.device.adb.AdbConnection
import com.wangzan101.mika.core.device.shell.HandoffNonces
import com.wangzan101.mika.core.device.shell.HelperHandoff
import com.wangzan101.mika.core.device.shell.NonceSlots
import com.wangzan101.mika.core.device.shell.NonceStore
import com.wangzan101.mika.shell.IMikaShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** Process-local handoff; a process restart deliberately requires a fresh helper launch. */
object EmbeddedPhoneHelper {
    private val token = Binder()
    private var slots = NonceSlots()
    private val nonces = HandoffNonces(object : NonceStore {
        override fun load() = slots
        override fun save(slots: NonceSlots) { this@EmbeddedPhoneHelper.slots = slots }
    }, SystemClock::elapsedRealtime, System::currentTimeMillis)
    private val launcher = Mutex()
    private val mutableShell = MutableStateFlow<IMikaShell?>(null)
    val shell = mutableShell.asStateFlow()

    @Synchronized
    internal fun offer(context: Context, extras: Bundle?, uid: Int, pid: Int): Bundle {
        fun rejected(reason: String) = Bundle().apply {
            putBoolean(HelperHandoff.KEY_ACCEPTED, false)
            putString(HelperHandoff.KEY_REASON, reason)
        }
        val binder = extras?.getBinder(HelperHandoff.KEY_BINDER)
        val reject = HelperHandoff.check(uid, pid, extras?.getInt(HelperHandoff.KEY_UID, -1) ?: -1,
            extras?.getInt(HelperHandoff.KEY_PID, -1) ?: -1, extras?.getString(HelperHandoff.KEY_APK),
            context.applicationInfo.sourceDir, binder != null)
        if (reject != null) return rejected(reject.name)
        val nonce = extras?.getString(HelperHandoff.KEY_NONCE)
        if (!nonces.matches(nonce)) return rejected("BadNonce")
        val remote = IMikaShell.Stub.asInterface(binder!!) ?: return rejected("NoBinder")
        val ids = runCatching { remote.identity() }.getOrNull()
        if (ids == null || ids.size < 2 || ids[0] != uid || ids[1] != pid) return rejected("BinderElsewhere")
        val next = nonces.accept(nonce) ?: return rejected("BadNonce")
        try {
            binder.linkToDeath({ synchronized(this) { if (mutableShell.value?.asBinder() === binder) mutableShell.value = null } }, 0)
        } catch (_: Exception) { nonces.clear(); return rejected("NoBinder") }
        mutableShell.value = remote
        return Bundle().apply {
            putBoolean(HelperHandoff.KEY_ACCEPTED, true)
            putString(HelperHandoff.KEY_NEXT, next)
            putBinder(HelperHandoff.KEY_TOKEN, token)
        }
    }

    suspend fun start(context: Context, port: Int) = launcher.withLock {
        require(port in 1..65535)
        if (shell.value != null) return@withLock
        val app = context.applicationContext
        val packageInfo = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val pin = HelperHandoff.certPin(packageInfo.signingInfo?.apkContentsSigners?.map { it.toByteArray() })
            ?: error("App signing certificate unavailable")
        val command = HelperHandoff.command(app.applicationInfo.sourceDir, app.packageName, Process.myUid(), pin)
        try {
            withContext(Dispatchers.IO) {
                AdbConnection.open("127.0.0.1", port, AndroidAdb.tls(AndroidAdb.identity(app))).use { connection ->
                    connection.exec(command).use { stream ->
                        stream.write(HelperHandoff.stdinLine(nonces.issueLaunch()))
                        withTimeout(20_000) { shell.first { it != null } }
                    }
                }
            }
        } catch (t: Throwable) {
            val previous = synchronized(this) {
                nonces.clear()
                mutableShell.value.also { mutableShell.value = null }
            }
            withContext(NonCancellable + Dispatchers.IO) { if (previous != null) runCatching { previous.destroy() } }
            throw t
        }
    }

    suspend fun stop() = launcher.withLock {
        val previous = synchronized(this) {
            nonces.clear()
            mutableShell.value.also { mutableShell.value = null }
        }
        withContext(Dispatchers.IO) { if (previous != null) runCatching { previous.destroy() } }
    }
}

/** Exported to shell only; authentication is checked again in offer(). */
class HelperHandoffProvider : ContentProvider() {
    override fun onCreate() = true
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? =
        if (method == HelperHandoff.METHOD_ATTACH) context?.let {
            EmbeddedPhoneHelper.offer(it, extras, Binder.getCallingUid(), Binder.getCallingPid())
        } else null
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
