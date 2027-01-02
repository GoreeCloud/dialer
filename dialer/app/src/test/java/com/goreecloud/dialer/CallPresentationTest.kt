package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class CallPresentationTest {
    @Test fun validConnectionTime() {
        assertEquals(5000L, CallPresentation.elapsedMillis(10000L,5000L))
        assertEquals(0L, CallPresentation.elapsedMillis(10000L,10000L))
    }
    @Test fun invalidOrImplausibleConnectionTime() {
        assertNull(CallPresentation.elapsedMillis(10000L,0L))
        assertNull(CallPresentation.elapsedMillis(10000L,10001L))
        assertNull(CallPresentation.elapsedMillis(Long.MAX_VALUE,1L))
    }
    @org.junit.Test fun callerIdentityRequiresUnlockedDeviceAndAllowedPresentation() {
        org.junit.Assert.assertFalse(CallPresentation.revealIdentity(false, true))
        org.junit.Assert.assertFalse(CallPresentation.revealIdentity(false, false))
        org.junit.Assert.assertFalse(CallPresentation.revealIdentity(true, false))
        org.junit.Assert.assertTrue(CallPresentation.revealIdentity(true, true))
    }
    @Test fun lockedPhoneShowsTheCallerOnlyWhenTheOwnerAllowsIt() {
        assertTrue(CallPresentation.revealIdentity(false, true, shownWhenLocked = true))
        assertFalse(CallPresentation.revealIdentity(false, true, shownWhenLocked = false))
        // A withheld caller stays withheld, whatever the setting.
        assertFalse(CallPresentation.revealIdentity(false, false, shownWhenLocked = true))
        assertFalse(CallPresentation.revealIdentity(true, false, shownWhenLocked = true))
    }
    @Test fun notificationNamesNobodyWhoCouldAppearOnALockedPhoneAgainstTheSetting() {
        assertTrue(CallPresentation.nameInNotification(true, true, true, false))
        assertFalse(CallPresentation.nameInNotification(true, false, true, false))
        assertFalse(CallPresentation.nameInNotification(false, true, true, false))
        assertTrue(CallPresentation.nameInNotification(false, false, true, true))
        assertFalse(CallPresentation.nameInNotification(true, true, false, true))
    }
    @Test fun clockIsShortUntilAnHour() {
        assertEquals("00:00", CallPresentation.clock(-5))
        assertEquals("04:12", CallPresentation.clock(252_900))
        assertEquals("1:00:01", CallPresentation.clock(3_601_000))
    }
    @Test fun aLabelBecomesASentence() {
        assertEquals("Calling from a mobile", CallPresentation.from("Mobile"))
        assertEquals("Calling from work", CallPresentation.from(" Work "))
        assertEquals("Calling from Summer house", CallPresentation.from("Summer house"))
        assertEquals("", CallPresentation.from(" ")); assertEquals("", CallPresentation.from(null))
    }
    @Test fun anAnsweredCallNeverUsesTheStyleAndroidRefuses() {
        for (sdk in 26..37) {
            assertFalse(CallPresentation.systemCallStyle(sdk, ringing = false, fullScreenAllowed = true, foreground = false))
            assertFalse(CallPresentation.systemCallStyle(sdk, ringing = true, fullScreenAllowed = false, foreground = false))
            assertEquals(sdk >= 31, CallPresentation.systemCallStyle(sdk, ringing = true, fullScreenAllowed = true, foreground = false))
            assertEquals(sdk >= 31, CallPresentation.systemCallStyle(sdk, ringing = true, fullScreenAllowed = false, foreground = true))
            assertFalse(CallPresentation.systemCallStyle(sdk, ringing = false, fullScreenAllowed = true, foreground = true))
        }
    }
}
