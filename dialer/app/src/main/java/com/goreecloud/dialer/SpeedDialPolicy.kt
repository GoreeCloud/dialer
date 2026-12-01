package com.goreecloud.dialer

/** Explicit full telephone numbers; short codes and service strings are excluded. */
internal object SpeedDialPolicy {
    val slots = 2..9
    fun number(raw: String): String? = PhoneMatcher.cleanNumber(raw)?.takeIf {
        val digits = it.removePrefix("+")
        digits.length in 7..15 && digits.all { c -> c in '0'..'9' }
    }
    fun assignment(slot: Int, raw: String): String? = if (slot in slots) number(raw) else null
}
