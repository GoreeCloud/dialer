package com.goreecloud.dialer

internal enum class ScreeningDecision { ALLOW, SILENCE, REJECT }

/** Explicit exact matches only. Allowlist wins; rejection is separately opt-in. */
internal object LocalScreeningPolicy {
    const val MAX_NUMBERS = 100

    fun normalize(raw: String): String? =
        PhoneMatcher.cleanNumber(raw)?.takeIf { value ->
            val digits = value.removePrefix("+")
            digits.length in 7..15 && digits.all { it in '0'..'9' }
        }

    fun decide(
        enabled: Boolean, incoming: Boolean, presentationAllowed: Boolean,
        emergencyRelated: Boolean, telephoneHandle: Boolean, raw: String?,
        selected: Set<String>, allowed: Set<String> = emptySet(),
        rejected: Set<String> = emptySet(), rejectEnabled: Boolean = false,
        emergencyCheckClear: Boolean = false
    ): ScreeningDecision {
        if (!enabled || !incoming || !presentationAllowed || emergencyRelated || !telephoneHandle) return ScreeningDecision.ALLOW
        val number = raw?.let(::normalize) ?: return ScreeningDecision.ALLOW
        if (number in allowed) return ScreeningDecision.ALLOW
        if (rejectEnabled && number in rejected) {
            // Failure or uncertainty in the additional platform emergency check must allow the call.
            return if (emergencyCheckClear) ScreeningDecision.REJECT else ScreeningDecision.ALLOW
        }
        return if (number in selected) ScreeningDecision.SILENCE else ScreeningDecision.ALLOW
    }

    fun shouldSilence(
        enabled: Boolean, incoming: Boolean, presentationAllowed: Boolean,
        emergencyRelated: Boolean, telephoneHandle: Boolean, raw: String?, selected: Set<String>
    ): Boolean = decide(enabled, incoming, presentationAllowed, emergencyRelated, telephoneHandle, raw, selected) == ScreeningDecision.SILENCE
}
