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
}
