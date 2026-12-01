package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class LocalScreeningPolicyTest {
    private val numbers = setOf("+12025550132")
    private fun decision(
        enabled: Boolean = true, incoming: Boolean = true, shown: Boolean = true,
        emergency: Boolean = false, telephone: Boolean = true, raw: String? = "+1 (202) 555-0132"
    ) = LocalScreeningPolicy.shouldSilence(enabled, incoming, shown, emergency, telephone, raw, numbers)

    @Test fun exactFormattedMatchOnly() {
        assertTrue(decision())
        assertFalse(decision(raw = "2025550132"))
        assertFalse(decision(raw = "+12025550133"))
        assertFalse(decision(raw = null))
    }

    @Test fun defaultsAndExceptionalCallsAreAllowed() {
        assertFalse(decision(enabled = false))
        assertFalse(decision(incoming = false))
        assertFalse(decision(shown = false))
        assertFalse(decision(emergency = true))
        assertFalse(decision(telephone = false))
    }

    @Test fun rejectsShortCodesAndControlStrings() {
        listOf("911", "112", "*1234567#", "tel:12025550132", "12025550132;1", "1".repeat(16), "")
            .forEach { assertNull(it, LocalScreeningPolicy.normalize(it)) }
        assertEquals("+12025550132", LocalScreeningPolicy.normalize("+1 (202) 555-0132"))
    }
}
