package com.goreecloud.dialer

/** Telecom's wall-clock connection time is converted to a bounded elapsed seed. */
internal object CallPresentation {
    fun revealIdentity(unlocked: Boolean, presentationAllowed: Boolean): Boolean =
        unlocked && presentationAllowed

    fun elapsedMillis(now: Long, connectedAt: Long): Long? =
        if (connectedAt <= 0L || connectedAt > now) null
        else (now - connectedAt).takeIf { it <= 7L * 24 * 60 * 60 * 1000 }
}
