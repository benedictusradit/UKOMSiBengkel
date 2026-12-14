package com.example.sibengkel2.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

object TokenStore {
    private const val PREFS_NAME = "sibengkel_secure_session"
    private const val TOKEN_KEY = "api_token"
    @Volatile private var preferences: android.content.SharedPreferences? = null

    fun initialize(context: Context) {
        if (preferences != null) return
        synchronized(this) {
            if (preferences == null) {
                val masterKey = MasterKey.Builder(context.applicationContext)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                preferences = EncryptedSharedPreferences.create(
                    context.applicationContext,
                    PREFS_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            }
        }
    }

    fun get(): String? = preferences?.getString(TOKEN_KEY, null)
    fun save(token: String) {
        checkNotNull(preferences) { "TokenStore belum diinisialisasi" }
            .edit().putString(TOKEN_KEY, token).apply()
    }
    fun clear() {
        preferences?.edit()?.remove(TOKEN_KEY)?.apply()
    }
}
