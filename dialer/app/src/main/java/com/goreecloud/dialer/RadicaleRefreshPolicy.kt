package com.goreecloud.dialer

/** Foreground-only, explicitly opted-in read scheduling. Times use monotonic milliseconds. */
internal object RadicaleRefreshPolicy {
    const val INTERVAL_MS = 15L * 60 * 1000
    const val RETRY_MS = 5L * 60 * 1000
    const val TICK_MS = 30L * 1000

    fun due(enabled: Boolean, remembered: Boolean, foreground: Boolean, contactsVisible: Boolean,
        unlocked: Boolean, activeCall: Boolean, busy: Boolean, now: Long, next: Long): Boolean =
        enabled && remembered && foreground && contactsVisible && unlocked && !activeCall && !busy && now >= next

    fun afterRestore(nowElapsed: Long, nowWall: Long, savedWall: Long): Long {
        // Future or invalid wall-clock timestamps must not suppress updates indefinitely.
        val age = if (savedWall in 1..nowWall) (nowWall - savedWall).coerceAtMost(INTERVAL_MS) else 0L
        return nowElapsed + INTERVAL_MS - age
    }

    fun afterAttempt(now: Long, success: Boolean): Long = now + if (success) INTERVAL_MS else RETRY_MS
}
