package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class SpeedDialAndIdentityTest {
    @Test fun speedDialRestrictsSlotsAndNumbers() {
        assertEquals("+12025550132", SpeedDialPolicy.assignment(2, "+1 (202) 555-0132"))
        assertNull(SpeedDialPolicy.assignment(1, "2025550132"))
        assertNull(SpeedDialPolicy.assignment(0, "2025550132"))
        assertNull(SpeedDialPolicy.assignment(10, "2025550132"))
        listOf("911", "112", "*1234567#", "tel:2025550132", "2025550132;1", "1".repeat(16))
            .forEach { assertNull(it, SpeedDialPolicy.assignment(9, it)) }
    }

    @Test fun callerIdentityRequiresExactUniqueName() {
        val contacts = listOf("Alice" to "+1 (202) 555-0132", "Bob" to "2025550132")
        assertEquals("Alice", CallerIdentity.contactName("+12025550132", contacts))
        assertEquals("Bob", CallerIdentity.contactName("2025550132", contacts))
        assertNull(CallerIdentity.contactName("5550132", contacts))
        assertNull(CallerIdentity.contactName("", contacts))
        assertNull(CallerIdentity.contactName("+12025550132", contacts + ("Other" to "+12025550132")))
        assertEquals("Alice", CallerIdentity.contactName("+12025550132", contacts + ("Alice" to "+12025550132")))
    }

    @Test fun callerDisplayNameRespectsPresentation() {
        assertNull(CallerIdentity.presentedName(false, "Hidden"))
        assertNull(CallerIdentity.presentedName(true, " "))
        assertEquals("Allowed", CallerIdentity.presentedName(true, " Allowed "))
    }

    @Test fun overviewCountsOnlySuppliedRecords() {
        assertEquals(RecentInsights(5, 2, 1, 1), RecentInsights.from(listOf(1, 2, 3, 3, 5)))
        assertEquals(RecentInsights(0, 0, 0, 0), RecentInsights.from(emptyList()))
    }
}
