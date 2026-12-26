package com.goreecloud.dialer

import android.telephony.PhoneNumberUtils
import java.util.Locale

/**
 * One key for the same telephone number, however it was written: "(312) 555-0142" in a
 * contact and "+13125550142" from the network. The country comes from the phone's own network
 * or SIM. Without one, or for a number Android does not accept, only equal digits match.
 */
internal object CallerNumber {
    fun key(raw: String, country: String?, format: (String, String) -> String? = ::international): String? {
        val number = SpeedDialPolicy.number(raw) ?: return null
        val region = country?.trim()?.takeIf { it.length == 2 }?.uppercase(Locale.ROOT) ?: return number
        return format(number, region)?.let(SpeedDialPolicy::number) ?: number
    }

    private fun international(number: String, region: String): String? =
        runCatching { PhoneNumberUtils.formatNumberToE164(number, region) }.getOrNull()
}
