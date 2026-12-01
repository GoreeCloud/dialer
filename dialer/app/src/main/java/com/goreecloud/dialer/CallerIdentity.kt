package com.goreecloud.dialer

/** Conservative offline lookup. No substring/country-code guesses or ambiguous names. */
internal object CallerIdentity {
    fun index(contacts: Iterable<Pair<String, String>>): Map<String, String> {
        val candidates = mutableMapOf<String, String>()
        val ambiguous = mutableSetOf<String>()
        for ((rawName, rawNumber) in contacts) {
            val number = SpeedDialPolicy.number(rawNumber) ?: continue
            val name = rawName.trim().takeIf { it.isNotBlank() && it.length <= 200 } ?: continue
            if (number in ambiguous) continue
            val previous = candidates[number]
            if (previous == null || previous == name) candidates[number] = name
            else {
                candidates.remove(number)
                ambiguous.add(number)
            }
        }
        return candidates.toMap()
    }

    fun contactName(raw: String, contacts: Iterable<Pair<String, String>>): String? =
        SpeedDialPolicy.number(raw)?.let { index(contacts)[it] }

    fun presentedName(presentationAllowed: Boolean, raw: String?): String? =
        if (presentationAllowed) raw?.trim()?.takeIf { it.isNotBlank() && it.length <= 200 } else null
}
