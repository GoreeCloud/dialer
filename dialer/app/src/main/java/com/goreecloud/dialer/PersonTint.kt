package com.goreecloud.dialer

import java.util.Locale

/**
 * A person keeps one color everywhere. It comes only from the name, so every GoreeCloud app and
 * every phone picks the same one without storing or sending anything. Contacts must use the same
 * order and the same rule.
 */
internal enum class PersonTint(val light: Long, val dark: Long) {
    Sea(0xFFB9E6EA, 0xFF1C4F58),
    Coral(0xFFFFD5C7, 0xFF6B3324),
    Plum(0xFFE6D8F7, 0xFF4A3570),
    Amber(0xFFFBE3AE, 0xFF5C4412),
    Leaf(0xFFD3EBCF, 0xFF2C5230),
    Rose(0xFFF9D3DF, 0xFF672F45),
    /** Nobody the phone knows. */
    Unknown(0xFFE4E4E4, 0xFF2E2E2E);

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
