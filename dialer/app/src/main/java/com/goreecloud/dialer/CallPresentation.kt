package com.goreecloud.dialer

import java.util.Locale

/** Telecom's wall-clock connection time is converted to a bounded elapsed seed. */
internal object CallPresentation {
    /** A withheld caller is never revealed. A locked phone reveals only when the owner allows it. */
    fun revealIdentity(unlocked: Boolean, presentationAllowed: Boolean, shownWhenLocked: Boolean = false): Boolean =
        presentationAllowed && (unlocked || shownWhenLocked)

    /**
     * A notification can stay up when the phone is locked later, so an ongoing call names nobody
     * unless the owner allows it on a locked phone.
     */
    fun nameInNotification(unlocked: Boolean, ringing: Boolean, presentationAllowed: Boolean, shownWhenLocked: Boolean): Boolean =
        presentationAllowed && (shownWhenLocked || (unlocked && ringing))

    /**
     * Android 12 and later refuse their own call style, and stop the app, unless the notification belongs to a
     * foreground service or may open in full screen. Only a call that rings uses it; a running one has Dialer's own buttons.
     */
    fun systemCallStyle(sdk: Int, ringing: Boolean, fullScreenAllowed: Boolean, foreground: Boolean): Boolean =
        sdk >= 31 && ringing && (foreground || fullScreenAllowed)

    fun elapsedMillis(now: Long, connectedAt: Long): Long? =
        if (connectedAt <= 0L || connectedAt > now) null
        else (now - connectedAt).takeIf { it <= 7L * 24 * 60 * 60 * 1000 }

    fun clock(elapsed: Long): String {
        val seconds = (elapsed / 1000).coerceAtLeast(0)
        val hours = seconds / 3600
        return if (hours > 0) String.format(Locale.ROOT, "%d:%02d:%02d", hours, seconds / 60 % 60, seconds % 60)
        else String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
    }

    /** "Calling from a mobile", from what the contact says about the number. Without a label there is nothing to say. */
    fun from(label: String?): String = when (val plain = label?.trim().orEmpty().lowercase(Locale.ROOT)) {
        "" -> ""
        "mobile" -> "Calling from a mobile"
        "home", "work" -> "Calling from $plain"
        else -> "Calling from ${label?.trim()}"
    }
}
