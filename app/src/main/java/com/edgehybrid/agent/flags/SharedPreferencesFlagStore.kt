package com.edgehybrid.agent.flags

import android.content.Context
import android.content.SharedPreferences

/**
 * Device-backed [FlagStore] using a dedicated, non-encrypted `SharedPreferences` file.
 *
 * Flags are not secrets (they only gate features), so they intentionally do NOT go into
 * `SecureKeyStore` — that store is for credentials. Plain preferences keep the dev menu
 * working even when no keys are configured.
 */
class SharedPreferencesFlagStore(context: Context) : FlagStore {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    override fun getBoolean(key: String, default: Boolean): Boolean = prefs.getBoolean(key, default)

    override fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    override fun getString(key: String, default: String): String =
        prefs.getString(key, default) ?: default

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    companion object {
        private const val FILE_NAME = "feature_flags"
    }
}
