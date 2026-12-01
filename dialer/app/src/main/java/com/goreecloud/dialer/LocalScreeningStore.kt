package com.goreecloud.dialer

import android.content.Context

/** Local user-selected telephone numbers only. No backup or network access. */
internal class LocalScreeningStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "goreecloud_dialer_screening", Context.MODE_PRIVATE
    )
    fun enabled(): Boolean = prefs.getBoolean("enabled", false)
    fun setEnabled(value: Boolean) { prefs.edit().putBoolean("enabled", value).apply() }
    fun numbers(): Set<String> = prefs.getStringSet("numbers", emptySet())?.toSet().orEmpty()
    fun add(raw: String): Boolean {
        val value = LocalScreeningPolicy.normalize(raw) ?: return false
        val current = numbers()
        if (value in current) return true
        if (current.size >= LocalScreeningPolicy.MAX_NUMBERS) return false
        prefs.edit().putStringSet("numbers", current + value).apply()
        return true
    }
    fun remove(value: String) { prefs.edit().putStringSet("numbers", numbers() - value).apply() }
    fun clear() { prefs.edit().clear().apply() }
}
