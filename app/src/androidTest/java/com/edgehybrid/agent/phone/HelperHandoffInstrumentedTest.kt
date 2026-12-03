package com.edgehybrid.agent.phone

import android.os.Binder
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import com.wangzan101.mika.core.device.shell.HelperHandoff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HelperHandoffInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun rejectsOrdinaryAppEvenWithPlausibleClaims() {
        val extras = Bundle().apply {
            putInt(HelperHandoff.KEY_UID, 2000)
            putInt(HelperHandoff.KEY_PID, 123)
            putString(HelperHandoff.KEY_APK, context.applicationInfo.sourceDir)
            putBinder(HelperHandoff.KEY_BINDER, Binder())
        }
        val response = EmbeddedPhoneHelper.offer(context, extras, context.applicationInfo.uid, 123)
        assertFalse(response.getBoolean(HelperHandoff.KEY_ACCEPTED))
        assertEquals("NotShell", response.getString(HelperHandoff.KEY_REASON))
    }

    @Test fun rejectsMissingOrWrongNonceBeforeContactingBinder() {
        val extras = Bundle().apply {
            putInt(HelperHandoff.KEY_UID, 2000)
            putInt(HelperHandoff.KEY_PID, 123)
            putString(HelperHandoff.KEY_APK, context.applicationInfo.sourceDir)
            putBinder(HelperHandoff.KEY_BINDER, Binder())
            putString(HelperHandoff.KEY_NONCE, "incorrect")
        }
        val response = EmbeddedPhoneHelper.offer(context, extras, 2000, 123)
        assertFalse(response.getBoolean(HelperHandoff.KEY_ACCEPTED))
        assertEquals("BadNonce", response.getString(HelperHandoff.KEY_REASON))
    }
}
