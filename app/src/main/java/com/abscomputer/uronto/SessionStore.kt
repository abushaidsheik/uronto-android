package com.abscomputer.uronto

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Stores the login token (and a cached copy of the last "me" response so the
 * home screen can paint instantly / offline).
 *
 * Primary store: EncryptedSharedPreferences (AES-256, key in Android
 * Keystore). If the device Keystore misbehaves we fall back to plain
 * MODE_PRIVATE preferences rather than locking the customer out - the
 * fallback is noted here and in README-BN.md.
 */
class SessionStore(context: Context) {

    private val prefs: SharedPreferences = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "uronto_secure_session",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        // Fallback only; token stays inside the app's private storage.
        context.getSharedPreferences("uronto_session_fallback", Context.MODE_PRIVATE)
    }

    var token: String?
        get() = prefs.getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().apply {
                if (value.isNullOrBlank()) remove(KEY_TOKEN) else putString(KEY_TOKEN, value)
            }.apply()
        }

    var cachedMeJson: String?
        get() = prefs.getString(KEY_ME_CACHE, null)
        set(value) {
            prefs.edit().apply {
                if (value.isNullOrBlank()) remove(KEY_ME_CACHE)
                else putString(KEY_ME_CACHE, value)
            }.apply()
        }

    /** True once the customer has been shown the Private DNS setup guide. */
    var setupGuideSeen: Boolean
        get() = prefs.getBoolean(KEY_SETUP_SEEN, false)
        set(value) = prefs.edit().putBoolean(KEY_SETUP_SEEN, value).apply()

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_TOKEN = "token"
        private const val KEY_ME_CACHE = "me_cache"
        private const val KEY_SETUP_SEEN = "setup_seen"
    }
}
