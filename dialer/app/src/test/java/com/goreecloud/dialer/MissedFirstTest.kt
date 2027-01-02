package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class MissedFirstTest {
    private val now = 1_000_000_000_000L
    private fun hours(ago: Int) = now - ago * 3_600_000L
    private fun missed(key: String?, ago: Int) = MissedFirst.Item(key, true, hours(ago))
    private fun spoke(key: String?, ago: Int) = MissedFirst.Item(key, false, hours(ago))
    private fun find(vararg calls: MissedFirst.Item, quiet: Set<String> = emptySet()) = MissedFirst.find(calls.toList(), now, quiet)

    @Test fun theNewestMissedCallerComesFirst() = assertEquals(MissedFirst.Found(0, 1), find(missed("a", 1), missed("b", 2)))
    @Test fun callsFromOnePersonAreCounted() = assertEquals(MissedFirst.Found(0, 2), find(missed("a", 1), missed("b", 2), missed("a", 3)))
    @Test fun countingStopsAtTheLastRealContact() = assertEquals(MissedFirst.Found(0, 1), find(missed("a", 1), spoke("a", 2), missed("a", 3)))
    @Test fun somebodyCalledBackIsDone() = assertEquals(MissedFirst.Found(2, 1), find(spoke("a", 1), missed("a", 2), missed("b", 3)))
    @Test fun nobodyIsLeft() = assertNull(find(spoke("a", 1), missed("a", 2)))
    @Test fun aHiddenNumberCannotBeCalledBack() = assertEquals(MissedFirst.Found(1, 1), find(missed(null, 1), missed("b", 2)))
    @Test fun quietCallersStayInTheList() = assertNull(find(missed("a", 1), quiet = setOf("a")))
    @Test fun oldCallsStayInTheList() {
        assertNotNull(find(missed("a", 47)))
        assertNull(find(missed("a", 49)))
    }
    @Test fun everybodyWhoStillWaitsIsCounted() {
        val all = MissedFirst.all(listOf(missed("a", 1), spoke("c", 2), missed("b", 3), missed("a", 4), missed("c", 5), missed(null, 6), missed("d", 60)), now)
        assertEquals(listOf(MissedFirst.Found(0, 2), MissedFirst.Found(2, 1)), all)
    }
    @Test fun noCalls() = assertNull(find())
    @Test fun plainWords() {
        assertEquals("Nora called", MissedFirst.title("Nora", 1))
        assertEquals("Nora called twice", MissedFirst.title("Nora", 2))
        assertEquals("(312) 555-0188 called 4 times", MissedFirst.title("(312) 555-0188", 4))
    }
}
