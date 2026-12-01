package com.goreecloud.dialer

import android.provider.CallLog

internal data class RecentInsights(val total: Int, val missed: Int, val incoming: Int, val outgoing: Int) {
    companion object {
        /** Values are the Android CallLog call types, not a lifetime history. */
        fun from(types: Iterable<Int>): RecentInsights {
            var total = 0
            var missed = 0
            var incoming = 0
            var outgoing = 0
            for (type in types) {
                total++
                when (type) {
                    CallLog.Calls.INCOMING_TYPE -> incoming++
                    CallLog.Calls.OUTGOING_TYPE -> outgoing++
                    CallLog.Calls.MISSED_TYPE -> missed++
                }
            }
            return RecentInsights(total, missed, incoming, outgoing)
        }
    }
}
