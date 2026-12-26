package com.goreecloud.dialer

import android.content.Context

/** How a call looks. Only two on-off choices, kept on this phone. */
internal class CallLook(context: Context) {
    private val prefs = context.getSharedPreferences("call_look", Context.MODE_PRIVATE)
    var fullPhoto: Boolean
        get() = prefs.getBoolean("full_photo", true)
        set(value) { prefs.edit().putBoolean("full_photo", value).apply() }
    /** Name and photo while the phone is locked. The founder chose on, December 25, 2026. */
    var showWhenLocked: Boolean
        get() = prefs.getBoolean("show_when_locked", true)
        set(value) { prefs.edit().putBoolean("show_when_locked", value).apply() }
    fun clear() { prefs.edit().clear().apply() }
}
