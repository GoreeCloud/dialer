package com.goreecloud.dialer

/** Only the currently selected, distinct Android default Phone app may receive a handoff. */
internal object CallHandoffPolicy {
    fun destination(ownPackage: String, defaultPackage: String?, number: String): String? {
        // Some OEM dialers execute service/MMI codes as they are entered.
        // Do not forward * or # sequences to a different app.
        val digits = number.removePrefix("+")
        if (digits.isEmpty() || digits.any { it !in '0'..'9' }) return null
        return defaultPackage?.takeIf { it.isNotBlank() && it != ownPackage }
    }
}
