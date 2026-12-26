package com.goreecloud.dialer

import android.telecom.Call
import org.junit.Assert.*
import org.junit.Test

class CallControlPolicyTest {
    @Test fun staleHoldButtonCannotResumeOrHoldUnexpectedCall() {
        val hold = Call.Details.CAPABILITY_HOLD
        assertTrue(CallControlPolicy.holdOrResume(Call.STATE_ACTIVE, Call.STATE_ACTIVE, hold))
        assertFalse(CallControlPolicy.holdOrResume(Call.STATE_ACTIVE, Call.STATE_ACTIVE, 0))
        assertFalse(CallControlPolicy.holdOrResume(Call.STATE_ACTIVE, Call.STATE_HOLDING, hold))
        assertFalse(CallControlPolicy.holdOrResume(Call.STATE_HOLDING, Call.STATE_ACTIVE, hold))
        assertTrue(CallControlPolicy.holdOrResume(Call.STATE_HOLDING, Call.STATE_HOLDING, 0))
        assertFalse(CallControlPolicy.holdOrResume(Call.STATE_ACTIVE, Call.STATE_DISCONNECTED, hold))
    }
    @Test fun conferenceRequiresActiveCallAndCurrentCapability() {
        val merge = Call.Details.CAPABILITY_MERGE_CONFERENCE
        val swap = Call.Details.CAPABILITY_SWAP_CONFERENCE
        assertTrue(CallControlPolicy.conference(Call.STATE_ACTIVE, merge, merge))
        assertFalse(CallControlPolicy.conference(Call.STATE_ACTIVE, swap, merge))
        assertFalse(CallControlPolicy.conference(Call.STATE_DISCONNECTING, merge, merge))
    }
    @Test fun resumeAndTonesRequireCurrentStates() {
        assertTrue(CallControlPolicy.resumeOther(Call.STATE_ACTIVE, Call.STATE_HOLDING))
        assertFalse(CallControlPolicy.resumeOther(Call.STATE_RINGING, Call.STATE_HOLDING))
        assertFalse(CallControlPolicy.resumeOther(Call.STATE_ACTIVE, Call.STATE_DISCONNECTED))
        assertTrue(CallControlPolicy.dtmf(Call.STATE_ACTIVE))
        for (state in listOf(Call.STATE_RINGING, Call.STATE_HOLDING, Call.STATE_DISCONNECTED, Call.STATE_DIALING)) assertFalse(CallControlPolicy.dtmf(state))
    }
}
