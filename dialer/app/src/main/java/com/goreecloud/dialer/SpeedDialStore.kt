package com.goreecloud.dialer

import android.content.Context

/** Eight user-entered shortcuts. Never dispatches a call or stores contact names. */
internal class SpeedDialStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("goreecloud_dialer_speed", Context.MODE_PRIVATE)
    fun number(slot: Int): String? =
        if (slot in SpeedDialPolicy.slots) prefs.getString("slot_$slot", null)?.let(SpeedDialPolicy::number)
        else null
    fun entries(): Map<Int, String> = SpeedDialPolicy.slots.mapNotNull { slot ->
        number(slot)?.let { slot to it }
    }.toMap()
    fun assign(slot: Int, raw: String): Boolean {
        val number = SpeedDialPolicy.assignment(slot, raw) ?: return false
        prefs.edit().putString("slot_$slot", number).apply()
        return true
    }
    fun remove(slot: Int) {
        if (slot in SpeedDialPolicy.slots) prefs.edit().remove("slot_$slot").apply()
    }
    fun clear() { prefs.edit().clear().apply() }
}
