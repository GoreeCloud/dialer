package com.goreecloud.dialer

import android.telecom.Call

/** Check the rendered intent against current Telecom state before sending commands. */
internal object CallControlPolicy {
    fun holdOrResume(rendered: Int, current: Int, capabilities: Int): Boolean =
        rendered == current && (current == Call.STATE_HOLDING ||
            (current == Call.STATE_ACTIVE && capabilities and Call.Details.CAPABILITY_HOLD != 0))

    fun conference(state: Int, capabilities: Int, required: Int): Boolean =
        state == Call.STATE_ACTIVE && capabilities and required != 0

    fun resumeOther(current: Int, other: Int): Boolean =
        current == Call.STATE_ACTIVE && other == Call.STATE_HOLDING

    fun dtmf(state: Int): Boolean = state == Call.STATE_ACTIVE
}
