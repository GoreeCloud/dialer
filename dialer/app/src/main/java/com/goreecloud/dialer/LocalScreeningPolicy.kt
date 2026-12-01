package com.goreecloud.dialer

/** Exact, formatting-only matching. No suffix matching, inference, or remote lookup. */
internal object LocalScreeningPolicy {
    const val MAX_NUMBERS = 100

    fun normalize(raw: String): String? =
        PhoneMatcher.cleanNumber(raw)?.takeIf { value ->
            val digits = value.removePrefix("+")
            digits.length in 7..15 && digits.all { it in '0'..'9' }
        }

    fun shouldSilence(
        enabled: Boolean, incoming: Boolean, presentationAllowed: Boolean,
        emergencyRelated: Boolean, telephoneHandle: Boolean, raw: String?, selected: Set<String>
    ): Boolean {
        if (!enabled || !incoming || !presentationAllowed || emergencyRelated || !telephoneHandle) return false
        return raw?.let(::normalize)?.let { it in selected } == true
    }
}
