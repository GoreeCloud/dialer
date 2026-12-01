package com.goreecloud.dialer

internal object SimSelectionPolicy {
    /** Never force an account for short codes, MMI, emergency or unknown emergency classification. */
    fun mayChoose(number: String, emergency: Boolean?): Boolean =
        emergency == false && SpeedDialPolicy.number(number) != null
}
