package com.heartpressed.simplehelptech.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class SecureStore(context: Context) : KeyValueStore {
    private val prefs: SharedPreferences

    init {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        prefs = EncryptedSharedPreferences.create(
            context,
            "simplehelp_secure_store",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    override fun get(key: String): String? = prefs.getString(key, null)

    override fun put(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    fun getBoolean(key: String, default: Boolean = false): Boolean = prefs.getBoolean(key, default)

    fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }
}

data class SavedCredentials(
    val serverURL: String,
    val username: String,
    val password: String,
)

class SettingsRepository(private val store: SecureStore) {
    fun loadCredentials(): SavedCredentials = SavedCredentials(
        serverURL = store.get(KEY_SERVER) ?: "https://hpconnect.me",
        username = store.get(KEY_USERNAME) ?: "",
        password = store.get(KEY_PASSWORD) ?: "",
    )

    fun saveCredentials(serverURL: String, username: String, password: String) {
        store.put(KEY_SERVER, CookiePersistence.normalizeServerURL(serverURL))
        store.put(KEY_USERNAME, username)
        store.put(KEY_PASSWORD, password)
    }

    var biometricEnabled: Boolean
        get() = store.getBoolean(KEY_BIOMETRIC, false)
        set(value) = store.putBoolean(KEY_BIOMETRIC, value)

    var rememberMachinePassword: Boolean
        get() = store.getBoolean(KEY_REMEMBER_MACHINE, true)
        set(value) = store.putBoolean(KEY_REMEMBER_MACHINE, value)

    var integrationAPIToken: String
        get() = store.get(KEY_INTEGRATION_TOKEN).orEmpty()
        set(value) = store.put(KEY_INTEGRATION_TOKEN, value.trim())

    companion object {
        private const val KEY_SERVER = "settings.serverURL"
        private const val KEY_USERNAME = "settings.username"
        private const val KEY_PASSWORD = "settings.password"
        private const val KEY_BIOMETRIC = "settings.biometric"
        private const val KEY_REMEMBER_MACHINE = "settings.rememberMachinePassword"
        private const val KEY_INTEGRATION_TOKEN = "settings.integrationAPIToken"
    }
}
