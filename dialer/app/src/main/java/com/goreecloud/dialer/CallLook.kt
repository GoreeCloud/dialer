package com.goreecloud.dialer

import android.content.Context

/** How Dialer and its calls look. A few choices, kept on this phone. */
internal class CallLook(context: Context) {
    private val prefs = context.getSharedPreferences("call_look", Context.MODE_PRIVATE)
    var fullPhoto: Boolean
        get() = prefs.getBoolean("full_photo", true)
        set(value) { prefs.edit().putBoolean("full_photo", value).apply() }
    /** Name and photo while the phone is locked. The founder chose on, December 25, 2026. */
    var showWhenLocked: Boolean
        get() = prefs.getBoolean("show_when_locked", true)
        set(value) { prefs.edit().putBoolean("show_when_locked", value).apply() }
    /** Names and faces in the widgets on the home screen. */
    var widgetNames: Boolean
        get() = prefs.getBoolean("widget_names", true)
        set(value) { prefs.edit().putBoolean("widget_names", value).apply() }
    var theme: AppTheme
        get() = AppTheme.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: AppTheme.Phone
        set(value) { prefs.edit().putString("theme", value.name).apply() }
    fun clear() { prefs.edit().clear().apply() }
}
