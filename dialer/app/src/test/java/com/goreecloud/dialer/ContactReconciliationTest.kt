package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class ContactReconciliationTest {
    private val a = ContactReconciliation.Profile("Sample Person", listOf("+12025550100", "+12025550101"))
    @Test fun exactCompleteSetOnly() {
        assertEquals(mapOf(0 to 1L), ContactReconciliation.links(mapOf(1L to a),
            listOf(a.copy(numbers = listOf("+1 (202) 555-0101", "+12025550100")))))
        assertTrue(ContactReconciliation.links(mapOf(1L to a),listOf(a.copy(numbers = a.numbers.take(1)))).isEmpty())
        assertTrue(ContactReconciliation.links(mapOf(1L to a),listOf(a.copy(name = "Different Person"))).isEmpty())
    }
    @Test fun ambiguousOrInvalidRemainSeparate() {
        assertTrue(ContactReconciliation.links(mapOf(1L to a,2L to a),listOf(a)).isEmpty())
        assertTrue(ContactReconciliation.links(mapOf(1L to a),listOf(a,a)).isEmpty())
        val invalid = a.copy(numbers = listOf("911"))
        assertTrue(ContactReconciliation.links(mapOf(1L to invalid),listOf(invalid)).isEmpty())
    }
}
