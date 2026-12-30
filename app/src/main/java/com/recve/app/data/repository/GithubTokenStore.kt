package com.recve.app.data.repository

import android.content.Context

/**
 * Stores the GitHub OAuth token in app-private storage.
 *
 * NOTE: for v0.1 this is plain private SharedPreferences (inside the app sandbox).
 * Hardening to EncryptedSharedPreferences / Keystore is tracked in the README roadmap.
 */
class GithubTokenStore(context: Context) {
    private val prefs = context.getSharedPreferences("recve_github", Context.MODE_PRIVATE)

    var token: String?
        get() = prefs.getString(KEY_TOKEN, null)
        set(value) {
            prefs.edit().apply {
                if (value == null) remove(KEY_TOKEN) else putString(KEY_TOKEN, value)
            }.apply()
        }

    fun clear() {
        token = null
    }

    private companion object {
        const val KEY_TOKEN = "token"
    }
}
