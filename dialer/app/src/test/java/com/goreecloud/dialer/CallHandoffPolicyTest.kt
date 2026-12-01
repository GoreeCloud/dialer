package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class CallHandoffPolicyTest {
    @Test fun neverHandsOffToSelfOrMissingDefault() {
        assertNull(CallHandoffPolicy.destination("com.example.dialer", null, "2025550100"))
        assertNull(CallHandoffPolicy.destination("com.example.dialer", "", "2025550100"))
        assertNull(CallHandoffPolicy.destination("com.example.dialer", "com.example.dialer", "2025550100"))
        assertEquals("com.example.phone", CallHandoffPolicy.destination("com.example.dialer", "com.example.phone", "+12025550100"))
    }
    @Test fun neverForwardsServiceCodesOrInvalidNumbers() {
        for (value in listOf("*#06#", "*123#", "+", "", "12+34", "abc")) {
            assertNull(CallHandoffPolicy.destination("com.example.dialer", "com.example.phone", value))
        }
        assertEquals("com.example.phone", CallHandoffPolicy.destination("com.example.dialer", "com.example.phone", "2025550100"))
    }
}
