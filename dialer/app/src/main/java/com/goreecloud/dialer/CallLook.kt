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
    /** While the phone is in use: the whole screen in place of a banner. */
    var fullWhenInUse: Boolean
        get() = prefs.getBoolean("full_when_in_use", false)
        set(value) { prefs.edit().putBoolean("full_when_in_use", value).apply() }
    /** Two large buttons in place of the slider. */
    var answerByTap: Boolean
        get() = prefs.getBoolean("answer_by_tap", false)
        set(value) { prefs.edit().putBoolean("answer_by_tap", value).apply() }
    var extraButton: ExtraButton
        get() = ExtraButton.entries.firstOrNull { it.name == prefs.getString("extra_button", null) } ?: ExtraButton.Message
        set(value) { prefs.edit().putString("extra_button", value.name).apply() }
    /** Mute and Speaker in the notification of a running call. */
    var callButtons: Boolean
        get() = prefs.getBoolean("call_buttons", true)
        set(value) { prefs.edit().putBoolean("call_buttons", value).apply() }
    var missedNotice: Boolean
        get() = prefs.getBoolean("missed_notice", true)
        set(value) { prefs.edit().putBoolean("missed_notice", value).apply() }
    /** Minutes until a missed call is mentioned once more. 0 is never. */
    var remindMinutes: Int
        get() = prefs.getInt("remind_minutes", 10).takeIf { it in REMIND } ?: 10
        set(value) { prefs.edit().putInt("remind_minutes", value).apply() }
    /** Names and faces in the widgets on the home screen. */
    var widgetNames: Boolean
        get() = prefs.getBoolean("widget_names", true)
        set(value) { prefs.edit().putBoolean("widget_names", value).apply() }
    var theme: AppTheme
        get() = AppTheme.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: AppTheme.Phone
        set(value) { prefs.edit().putString("theme", value.name).apply() }
    fun clear() { prefs.edit().clear().apply() }

    companion object { val REMIND = listOf(0, 10, 30, 60) }
}
