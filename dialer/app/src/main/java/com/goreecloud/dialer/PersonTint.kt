package com.goreecloud.dialer

import java.util.Locale

/**
 * A person keeps one color everywhere. It comes only from the name, so every GoreeCloud app and
 * every phone picks the same one without storing or sending anything. Contacts must use the same
 * order and the same rule.
 */
/** [light] and [dark] are backgrounds. [ink] is the text on [light], with at least 7 to 1. */
internal enum class PersonTint(val light: Long, val dark: Long, val ink: Long) {
    Sea(0xFFB9E6EA, 0xFF1C4F58, 0xFF063F49),
    Coral(0xFFFFD5C7, 0xFF6B3324, 0xFF5A1F0B),
    Plum(0xFFE6D8F7, 0xFF4A3570, 0xFF37195F),
    Amber(0xFFFBE3AE, 0xFF5C4412, 0xFF4A3300),
    Leaf(0xFFD3EBCF, 0xFF2C5230, 0xFF143E18),
    Rose(0xFFF9D3DF, 0xFF672F45, 0xFF4A0E2B),
    /** Nobody the phone knows. */
    Unknown(0xFFE4E4E4, 0xFF2E2E2E, 0xFF202020);

    companion object {
        fun of(name: String?): PersonTint {
            val plain = name?.trim()?.replace(Regex("\\s+"), " ")?.lowercase(Locale.ROOT)
            if (plain.isNullOrEmpty()) return Unknown
            // FNV-1a, 32 bits, over UTF-8.
            var hash = 0x811C9DC5L
            for (byte in plain.toByteArray(Charsets.UTF_8)) {
                hash = hash xor (byte.toLong() and 0xFF)
                hash = (hash * 0x01000193L) and 0xFFFFFFFFL
            }
            return entries[(hash % 6L).toInt()]
        }
    }
}
