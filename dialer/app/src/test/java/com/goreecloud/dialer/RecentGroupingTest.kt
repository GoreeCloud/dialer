package com.goreecloud.dialer

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentGroupingTest {
    @Test fun adjacentSameDayAndTypeOnly() {
        val a = RecentGrouping.Key("+12025550100", 2, "day1")
        val b = a.copy(type = 3)
        val c = a.copy(day = "day2")
        val result = RecentGrouping.group(listOf(a, a, b, a, c)) { it }
        assertEquals(listOf(2, 1, 1, 1), result.map { it.size })
    }
    @Test fun withheldNumbersNeverMerged() {
        val hidden = listOf("hidden", "hidden", "hidden")
        assertEquals(listOf(1, 1, 1), RecentGrouping.group(hidden) { null }.map { it.size })
    }
}
