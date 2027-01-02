package com.goreecloud.dialer

import android.app.Application
import com.goreecloud.ui.material3.GoreeScreenshots

class DialerApp : Application() {
    /** One screenshot setting for every window of the app. Allowed until the person chooses otherwise; sign-in windows start blocked. */
    internal lateinit var screenshots: GoreeScreenshots
        private set

    override fun onCreate() {
        super.onCreate()
        screenshots = GoreeScreenshots.install(this, startsBlocked = false)
    }
}
