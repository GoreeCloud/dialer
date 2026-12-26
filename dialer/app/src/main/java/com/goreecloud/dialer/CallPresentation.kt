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
     * Android 12 and later refuse its own call style, and stop the app, unless the notification may
     * open in full screen or belongs to a foreground service. This service is neither once a call
     * is answered, so only a ringing call that may open in full screen uses that style.
     */
    fun systemCallStyle(sdk: Int, ringing: Boolean, fullScreenAllowed: Boolean): Boolean =
        sdk >= 31 && ringing && fullScreenAllowed

    fun elapsedMillis(now: Long, connectedAt: Long): Long? =
        if (connectedAt <= 0L || connectedAt > now) null
        else (now - connectedAt).takeIf { it <= 7L * 24 * 60 * 60 * 1000 }

    fun clock(elapsed: Long): String {
        val seconds = (elapsed / 1000).coerceAtLeast(0)
        val hours = seconds / 3600
        return if (hours > 0) String.format(Locale.ROOT, "%d:%02d:%02d", hours, seconds / 60 % 60, seconds % 60)
        else String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
    }

    /** "Nora Field" becomes two lines. One word, or more than two, wraps by itself. */
    fun stacked(name: String): String {
        val words = name.trim().split(Regex("\\s+"))
        return if (words.size == 2) words.joinToString("\n") else words.joinToString(" ")
    }
}
