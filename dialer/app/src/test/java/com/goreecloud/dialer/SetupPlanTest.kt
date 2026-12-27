package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class SetupPlanTest {
    @Test fun aDeviceWithoutAPhoneRoleIsNotAskedForIt() {
        assertEquals(SetupStep.entries, SetupPlan.steps(true))
        assertEquals(listOf(SetupStep.Hello, SetupStep.Access, SetupStep.Ready), SetupPlan.steps(false))
    }
    @Test fun onlySomebodyNewGetsTheGuide() {
        assertTrue(SetupPlan.wanted(done = false, asked = false, phoneApp = false, contacts = false))
        assertTrue(SetupPlan.wanted(done = false, asked = false, phoneApp = true, contacts = false))
        assertFalse("shown before", SetupPlan.wanted(done = true, asked = false, phoneApp = false, contacts = false))
        assertFalse("wants to dial", SetupPlan.wanted(done = false, asked = true, phoneApp = false, contacts = false))
        assertFalse("uses Dialer already", SetupPlan.wanted(done = false, asked = false, phoneApp = true, contacts = true))
    }
}
