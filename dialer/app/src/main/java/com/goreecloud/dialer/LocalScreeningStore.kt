package com.goreecloud.dialer

import android.content.Context

/** App-private rule lists; no backup, network, or history mutation. */
internal class LocalScreeningStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("goreecloud_dialer_screening", Context.MODE_PRIVATE)
    fun enabled(): Boolean = prefs.getBoolean("enabled", false)
    fun setEnabled(value: Boolean) { prefs.edit().putBoolean("enabled", value).apply() }
    fun rejectEnabled(): Boolean = prefs.getBoolean("reject_enabled", false)
    fun setRejectEnabled(value: Boolean) { prefs.edit().putBoolean("reject_enabled", value).apply() }
    fun numbers(): Set<String> = rules("numbers")
    fun allowed(): Set<String> = rules("allow")
    fun rejected(): Set<String> = rules("reject")
    fun add(raw: String): Boolean = addRule("numbers", raw)
    fun addAllowed(raw: String): Boolean = addRule("allow", raw)
    fun addRejected(raw: String): Boolean = addRule("reject", raw)
    fun remove(value: String) = removeRule("numbers", value)
    fun removeAllowed(value: String) = removeRule("allow", value)
    fun removeRejected(value: String) = removeRule("reject", value)
    fun clear() { prefs.edit().clear().apply() }
    private fun rules(key: String): Set<String> = prefs.getStringSet(key, emptySet())?.toSet().orEmpty()
    private fun addRule(key: String, raw: String): Boolean {
        val value = LocalScreeningPolicy.normalize(raw) ?: return false
        val current = rules(key)
        if (value in current) return true
        if (current.size >= LocalScreeningPolicy.MAX_NUMBERS) return false
        prefs.edit().putStringSet(key, current + value).apply()
        return true
    }
    private fun removeRule(key: String, value: String) {
        prefs.edit().putStringSet(key, rules(key) - value).apply()
    }
}
