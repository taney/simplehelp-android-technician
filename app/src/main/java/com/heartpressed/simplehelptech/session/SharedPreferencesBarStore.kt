package com.heartpressed.simplehelptech.session

import android.content.Context

class SharedPreferencesBarStore(context: Context) : BarPreferenceStore {
    private val prefs = context.getSharedPreferences("simplehelp_session_bars", Context.MODE_PRIVATE)

    override fun getStringList(key: String): List<String>? {
        val raw = prefs.getString(key, null) ?: return null
        if (raw.isEmpty()) return emptyList()
        return raw.split('\u001f')
    }

    override fun putStringList(key: String, value: List<String>) {
        prefs.edit().putString(key, value.joinToString("\u001f")).apply()
    }

    override fun contains(key: String): Boolean = prefs.contains(key)
}
