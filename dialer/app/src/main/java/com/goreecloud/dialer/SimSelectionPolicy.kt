package com.goreecloud.dialer

internal object SimSelectionPolicy {
    // getPhoneAccount requires READ_PHONE_NUMBERS for target SDK 31+ on Android 12+.
    fun requiresPhoneNumbersPermission(api: Int): Boolean = api >= 31

    /** Never force an account for short codes, MMI, emergency or unknown emergency classification. */
    fun mayChoose(number: String, emergency: Boolean?): Boolean =
        emergency == false && SpeedDialPolicy.number(number) != null
}
