package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class ScreeningAndSimPolicyTest {
    private val number = "+12025550132"
    private fun decision(allow: Set<String> = emptySet(), block: Set<String> = setOf(number),
        reject: Boolean = true, emergency: Boolean = false, check: Boolean = true,
        visible: Boolean = true, raw: String? = number, enabled: Boolean = true,
        incoming: Boolean = true) = LocalScreeningPolicy.decide(enabled, incoming, visible, emergency,
        true, raw, setOf(number), allow, block, reject, check)

    @Test fun explicitRejectAndAllowPrecedence() {
        assertEquals(ScreeningDecision.REJECT, decision())
        assertEquals(ScreeningDecision.ALLOW, decision(allow = setOf(number)))
        assertEquals(ScreeningDecision.SILENCE, decision(reject = false))
        assertEquals(ScreeningDecision.SILENCE, decision(block = emptySet()))
    }
    @Test fun uncertaintyOrHiddenCallerFailsOpen() {
        assertEquals(ScreeningDecision.ALLOW, decision(check = false))
        assertEquals(ScreeningDecision.ALLOW, decision(emergency = true))
        assertEquals(ScreeningDecision.ALLOW, decision(visible = false))
        assertEquals(ScreeningDecision.ALLOW, decision(raw = "2025550132"))
        assertEquals(ScreeningDecision.ALLOW, decision(enabled = false))
        assertEquals(ScreeningDecision.ALLOW, decision(incoming = false))
    }
    @Test fun simSelectionAvoidsEmergencyAndShortCodes() {
        assertTrue(SimSelectionPolicy.mayChoose(number, false))
        assertFalse(SimSelectionPolicy.mayChoose(number, true))
        assertFalse(SimSelectionPolicy.mayChoose(number, null))
        assertFalse(SimSelectionPolicy.mayChoose("911", false))
        assertFalse(SimSelectionPolicy.mayChoose("*1234567#", false))
    }
    @Test fun accountDetailPermissionFollowsAndroidVersion() {
        assertFalse(SimSelectionPolicy.requiresPhoneNumbersPermission(26))
        assertFalse(SimSelectionPolicy.requiresPhoneNumbersPermission(30))
        assertTrue(SimSelectionPolicy.requiresPhoneNumbersPermission(31))
        assertTrue(SimSelectionPolicy.requiresPhoneNumbersPermission(37))
    }
}
