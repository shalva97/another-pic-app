package com.example.picapp.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class TokenRepository(context: Context) {

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = context.getSharedPreferences(
        "picapp_secure_prefs",
        Context.MODE_PRIVATE
    )

    fun saveCredentials(authToken: String, ct0: String) {
        prefs.edit()
            .putString(KEY_AUTH_TOKEN, authToken)
            .putString(KEY_CT0, ct0)
            .apply()
    }

    fun getAuthToken(): String? = prefs.getString(KEY_AUTH_TOKEN, null)

    fun getCt0(): String? = prefs.getString(KEY_CT0, null)

    fun clearCredentials() {
        prefs.edit()
            .remove(KEY_AUTH_TOKEN)
            .remove(KEY_CT0)
            .apply()
    }

    fun hasCredentials(): Boolean = getAuthToken() != null && getCt0() != null

    companion object {
        private const val KEY_AUTH_TOKEN = "auth_token"
        private const val KEY_CT0 = "ct0"
    }
}
