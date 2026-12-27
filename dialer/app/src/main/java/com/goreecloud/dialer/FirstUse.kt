package com.goreecloud.dialer

import android.content.Context

/** What somebody has already been shown. Two on-off marks on this phone, nothing about the person. */
internal class FirstUse(context: Context) {
    private val prefs = context.getSharedPreferences("first_use", Context.MODE_PRIVATE)
    var setupDone: Boolean
        get() = prefs.getBoolean("setup_done", false)
        set(value) { prefs.edit().putBoolean("setup_done", value).apply() }
    var tipsDone: Boolean
        get() = prefs.getBoolean("tips_done", false)
        set(value) { prefs.edit().putBoolean("tips_done", value).apply() }
}

/** The steps of the setup guide. A step that has nothing to ask on this device is left out. */
internal enum class SetupStep { Hello, PhoneApp, Access, Ready }

internal object SetupPlan {
    fun steps(phoneAppPossible: Boolean): List<SetupStep> = SetupStep.entries.filter { it != SetupStep.PhoneApp || phoneAppPossible }
    /**
     * Only somebody who opens Dialer itself gets the guide. A number to dial or a call never waits for it,
     * and neither does somebody who already uses Dialer as the phone app with their contacts.
     */
    fun wanted(done: Boolean, asked: Boolean, phoneApp: Boolean, contacts: Boolean): Boolean = !done && !asked && !(phoneApp && contacts)
}
