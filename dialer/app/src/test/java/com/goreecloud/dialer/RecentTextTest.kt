package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class RecentTextTest {
    @Test fun lengths() {
        assertNull(RecentText.length(0))
        assertEquals("42 sec", RecentText.length(42))
        assertEquals("18 min", RecentText.length(18 * 60 + 59))
        assertEquals("1 h", RecentText.length(3600))
        assertEquals("2 h 5 min", RecentText.length(7500))
    }
    @Test fun days() {
        val today = LocalDate.of(2026, 12, 26)
        fun day(date: LocalDate) = RecentText.day(date, today, Locale.US)
        assertEquals("Today", day(today))
        assertEquals("Yesterday", day(today.minusDays(1)))
        assertEquals("Thursday", day(today.minusDays(2)))
        assertEquals("December 19", day(today.minusDays(7)))
        assertEquals("December 26, 2025", day(today.minusYears(1)))
        // A wrong clock must not say Today.
        assertEquals("December 27", day(today.plusDays(1)))
    }
}
