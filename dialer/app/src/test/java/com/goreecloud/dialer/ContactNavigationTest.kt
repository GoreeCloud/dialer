package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class ContactNavigationTest {
    @Test fun sectionsAreStableAndAccentInsensitive() {
        assertEquals("E", ContactNavigation.section(" Émile"))
        assertEquals("A", ContactNavigation.section("alice"))
        assertEquals("#", ContactNavigation.section("123"))
        assertEquals("#", ContactNavigation.section(""))
        assertEquals(listOf("A","E","Z","#"), ContactNavigation.sections(listOf("Zed","Émile","alice","123","Ann")))
    }
    @Test fun paginationIsBounded() {
        assertEquals(100, ContactNavigation.nextLimit(50, 200))
        assertEquals(72, ContactNavigation.nextLimit(50, 72))
        assertEquals(0, ContactNavigation.nextLimit(0, 0))
        assertEquals(Int.MAX_VALUE, ContactNavigation.nextLimit(Int.MAX_VALUE-1, Int.MAX_VALUE))
    }
}
