package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class RadicaleRefreshPolicyTest {
    private fun due(enabled: Boolean = true, saved: Boolean = true, foreground: Boolean = true,
        visible: Boolean = true, unlocked: Boolean = true, call: Boolean = false,
        busy: Boolean = false, now: Long = 100, next: Long = 100) =
        RadicaleRefreshPolicy.due(enabled, saved, foreground, visible, unlocked, call, busy, now, next)

    @Test fun optInAndForegroundGates() {
        assertTrue(due())
        assertFalse(due(enabled = false))
        assertFalse(due(saved = false))
        assertFalse(due(foreground = false))
        assertFalse(due(visible = false))
        assertFalse(due(unlocked = false))
        assertFalse(due(call = true))
        assertFalse(due(busy = true))
        assertFalse(due(now = 99))
    }
    @Test fun boundedClockChangesAndRetry() {
        val period = RadicaleRefreshPolicy.INTERVAL_MS
        assertEquals(100L, RadicaleRefreshPolicy.afterRestore(100, period + 1, 1))
        assertEquals(100L + period, RadicaleRefreshPolicy.afterRestore(100, 1000, 2000))
        assertEquals(100L + period, RadicaleRefreshPolicy.afterRestore(100, 1000, 0))
        assertEquals(100L + period - 500, RadicaleRefreshPolicy.afterRestore(100, 1000, 500))
        assertEquals(100L + period, RadicaleRefreshPolicy.afterAttempt(100, true))
        assertEquals(100L + RadicaleRefreshPolicy.RETRY_MS, RadicaleRefreshPolicy.afterAttempt(100, false))
    }
}
